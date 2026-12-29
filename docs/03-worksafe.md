# Phase 3: WorkSafe Heat Alerts

**Goal:** warn the right person before dangerous heat arrives, and keep trying until someone confirms.

**Skills:** transactions, locking, RabbitMQ, the outbox pattern, email, events, AOP.

> **Since phase 7,** the backend is five services. Heat risk, alerts and the outbox are in `core`, and emails are in `notification`. The [phase 7 guide](07-microservices.md) explains the split.

## 1. See it happen

Start everything as in phase 2. `docker compose up -d` now also starts RabbitMQ and a test mailbox.

1. Sign in at <http://localhost:5173> as `manager@demo.test`.
2. On the Sites page, press **Simulate heat** on Gazipur Factory.
3. Open the test mailbox at <http://localhost:8025>. The supervisor has an email.
4. Wait a little over a minute. The alert escalates, and the manager gets an email too.
5. In a private window, sign in as `supervisor@demo.test` and press **I have seen this**.
6. Press **Show history** to see every step.

The simulate button only exists in local development. The next real forecast, within 30 minutes, removes the simulated heat. Escalation takes 1 minute locally and 15 minutes otherwise.

| Page | Address | Sign in |
|---|---|---|
| Test mailbox | <http://localhost:8025> | Not needed |
| RabbitMQ admin | <http://localhost:15672> | `terrawatch` / `terrawatch` |

## 2. How heat risk is calculated

We use the [US National Weather Service heat index](https://www.wpc.ncep.noaa.gov/html/heatindex_equation.shtml). It combines temperature and humidity, because sweat cools us less in humid air.

| Level | Feels like, from |
|---|---|
| Caution | 27 °C (80 °F) |
| Extreme caution | 32 °C (90 °F) |
| Danger | 39 °C (103 °F) |
| Extreme danger | 52 °C (125 °F) |

Each site chooses the level that triggers an alert.

**Limits:** the formula assumes shade and light wind, so full sun feels hotter. Machines and clothing inside a factory add heat that we cannot see. Do not rely on this for real safety decisions.

## 3. What happens, step by step

```text
WeatherPoller       every 30 minutes, or when a site is saved
  -> RiskService      saves the forecast, finds the dangerous hours
  -> AlertService     opens, updates or closes the alert      } one
  -> Outbox           stores the message to send              } transaction

OutboxRelay         every 2 seconds, sends waiting messages to RabbitMQ
  -> AlertEmailListener -> email

AlertScheduler      every 10 seconds, escalates or closes alerts
```

Rules:

- An alert opens up to 3 hours before the heat starts.
- One period of heat is one alert. A dip of up to 2 hours does not split it.
- If the risk rises, an earlier confirmation no longer counts, and people are told again.
- When it ends, the alert records whether anyone confirmed.

`AlertFlowTests` describes each rule in one short test. Read it first.

## 4. The three hard problems

### Problem 1: saving and sending cannot be one step

Suppose we save the alert and then send a message. If the application crashes in between, the alert exists and nobody is told. If we send first and the save fails, people get an email about nothing.

**Answer: the outbox pattern.** We save the message in our own database, in the same transaction as the alert. Both are saved or neither is. A separate job then sends waiting messages, and tries again if RabbitMQ is down.

Try it: run `docker compose stop rabbitmq`, simulate heat, then run `docker compose start rabbitmq`. The email arrives late, but it arrives.

### Problem 2: a message can arrive twice

If the application crashes after sending but before marking the message as sent, it sends it again. This is called at-least-once delivery.

**Answer: an idempotent receiver.** Each message has an ID, and we record the IDs we have handled. A repeat is ignored. One small gap remains: a crash right after the email leaves, but before our record is saved, can still cause a second email. For a safety alert, twice is better than never.

If sending keeps failing, RabbitMQ moves the message to `notification.email.failed`, a dead-letter queue. It waits there for a person, instead of blocking the others.

### Problem 3: two things happen at the same moment

A supervisor confirms at the exact moment the job escalates. Or two people confirm together.

**Answer: lock the row.** Whoever comes second waits, then sees what the first one did.

| | Pessimistic lock | Optimistic lock |
|---|---|---|
| How | `SELECT ... FOR UPDATE` | A `@Version` column |
| If two collide | The second waits | The second fails |
| Best when | Collisions are likely, or failing is bad | Collisions are rare |

We use the pessimistic lock, because a supervisor's confirmation should not fail just because a job was running. `@Version` stays as a safety net.

There is one more protection. The confirm request includes the level shown on screen. If the risk has risen since then, the server refuses and asks the person to look again.

## 5. Reading order

Under `backend/<service>/src/main/java/com/terrawatch/`. The service is `notification` for emails and `core` for the rest:

| Step | File | What to look for |
|---|---|---|
| 1 | `risk/HeatIndex`, `risk/RiskPeriod` | Plain Java with no Spring, so it is easy to test |
| 2 | `risk/RiskService` | Saves, then publishes an event |
| 3 | `alerts/Alert` | The state changes, all in one place |
| 4 | `alerts/AlertService` | The rules. The most important file |
| 5 | `alerts/AlertRepository` | Locking queries |
| 6 | `outbox/Outbox`, `outbox/OutboxRelay` | `MANDATORY`, `skip locked`, confirms |
| 7 | `notification/NotificationQueues` | Queue and dead-letter setup |
| 8 | `notification/AlertEmailSender` | Ignoring repeats |
| 9 | `audit/AuditAspect` | AOP: logging actions without touching the services |

## 6. Details worth knowing

- **Modules talk through events.** The risk module does not know that alerts exist.
- **Two kinds of listener.** `@EventListener` runs inside the transaction, so the alert and forecast are saved together. `@TransactionalEventListener` waits for the commit, so a new site exists before we fetch its weather.
- **The database enforces the rule too.** A partial unique index allows one active alert per site.
- **Alerts have no foreign key to sites.** Deleting a site must not delete its safety history.
- **Tests control the clock.** Code asks an injected `Clock` for the time, so testing 15 minutes takes no time.
- **`skip locked`** lets two copies of the application share the outbox without sending the same message.

## 7. Known gaps

| Gap | Plan |
|---|---|
| Failed emails need a manual look | Done in phase 4: `emails replay` in the admin CLI |
| The page asks for news every 10 seconds | Done in phase 5 |
| Alert text is English only | Phase 6: Bangla |
| No setting for quiet hours or days off | Not planned yet |

## 8. Interview questions

1. What is the outbox pattern, and which problem does it solve?
2. What does at-least-once delivery mean for the receiver?
3. When would you choose pessimistic over optimistic locking?
4. What is a dead-letter queue?
5. What does `Propagation.MANDATORY` do, and why use it here?
6. What is AOP good for, and when is it a bad idea?
7. Why not just call the email service from the alert service?

<details>
<summary>Short answers</summary>

1. It stores messages in the same database transaction as the change. It solves the dual-write problem: a database and a broker cannot share one simple transaction.
2. The same message can arrive more than once, so handling it twice must have the same result as once.
3. When collisions are likely, or when failing and retrying is worse than waiting briefly.
4. A queue for messages that could not be processed, so they are kept but do not block others.
5. It throws an exception if no transaction is running. An outbox entry saved outside the transaction would lose its guarantee.
6. Concerns that repeat across many classes, such as auditing, security and transactions. It is a bad idea for business rules, because the code no longer shows what happens.
7. The transaction would stay open during a slow network call, and a mail outage would stop alerts from being saved.

</details>

## 9. Practise

1. Stop RabbitMQ, simulate heat, and look at the `outbox_event` table. Start it again and watch `published_at` fill in.
2. In `AlertRepository`, remove `@Lock` from `findForUpdate` and run `AlertDeliveryTests`. What happens, and what does `@Version` do about it? Put it back afterwards.
3. Draw the alert states and the arrows between them from memory. Then compare with `Alert`.
