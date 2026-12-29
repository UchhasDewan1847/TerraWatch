# Phase 7: Microservices

**Goal:** split the application so that a problem in one part does not stop the others. Above all, heat alerts must work while the assistant is down.

**Skills:** Spring Cloud Gateway, circuit breakers, messaging between services, the outbox pattern, one database per service, Docker builds, security between services.

## 1. See it happen

Start everything from the main folder. The first build takes several minutes:

```bash
docker compose up -d --build
cd frontend && npm run dev
```

**Stop the assistant and watch alerts work**

1. Sign in at <http://localhost:5173> as `manager@demo.test`. The password is `terrawatch-demo`.
2. Stop the assistant: `docker compose stop assistant`
3. Press **Simulate heat at Gazipur Factory**. The alert opens, and the email arrives at <http://localhost:8025>.
4. Press **Message for the team**. The page says that the assistant is not available and that alerts still work.
5. Start it again: `docker compose start assistant`

**Useful commands**

| You want to | Command |
|---|---|
| See what runs | `docker compose ps` |
| Read one service's log | `docker compose logs -f core` |
| See the memory in use | `docker stats` |
| Use your changes in one service | `docker compose up -d --build core` |
| Run all tests | `./mvnw test` in `backend` |
| Finish for the day | `docker compose stop` |

**Run one service in your IDE**, for example to set breakpoints:

```bash
./run-in-ide notification
```

This stops `notification` in Docker and points the others to your computer. Then start `NotificationApplication` in the IDE. For `core`, also set the profile `local`. `docker compose up -d` brings everything back into Docker.

## 2. What we built

```text
Browser --> gateway --> core ---------> PostgreSQL (its own database)
               |          ^  ^
               |          |  +--- "May this user see alert 5?" --- notification, assistant
               |          +------ "Which sites are there?" ------- ingestion
               +------> notification --> MongoDB, its own PostgreSQL database, email
               +------> assistant -----> its own PostgreSQL database, Python service, Claude

Messages through RabbitMQ
  core         -- alert changed ------> assistant      writes a better text
  core         -- please send email --> notification
  core         -- weather wanted -----> ingestion      for a new site
  ingestion    -- forecast -----------> core           calculates the risk
  notification -- write this down ----> core           audit log
  everyone     -- live news ----------> notification   to open browsers

Kafka
  ingestion -- earthquakes --> core, and the archive
```

| Service | Port in Docker | If it is down |
|---|---|---|
| gateway | 8080 | Nothing can be reached. On a server, run two copies |
| core | 8081 | No pages and no new alerts. Emails already in the queue are still sent |
| ingestion | 8082 | Forecasts and earthquakes get old. Alerts from known forecasts still work |
| notification | 8083 | No chat and no live news. Emails wait in the queue |
| assistant | 8084 | Fixed alert texts only |

Only the gateway can be reached from outside Docker.

Besides the five services, `backend` has three small libraries: `common` (security, message formats), `core-client` (questions to core) and `testing`.

## 3. Ideas explained

**Message or question?** If the sender does not need an answer, it sends a message. That works even when the receiver is down. If it needs an answer now, it asks over HTTP. That is simple, but both must be running. We ask only one service, `core`, and only when we must.

**Circuit breaker.** When half of the last calls to a service failed, we stop calling it for 10 seconds and fail at once. This gives the service time to recover, and visitors do not wait for nothing. Then two calls may try again. "Not found" does not count as a failure, because the service did answer.

**Outbox.** `core` cannot save an alert and send a message in one step, because the database and RabbitMQ do not share transactions. So it saves the message in its own database, together with the alert. A second step sends it, and repeats that until RabbitMQ confirms. Phase 3 did this for emails. Now all important messages from `core` use it.

**Who may see what?** Only `core` knows. When you open a chat, `notification` passes your token on and asks. If `core` cannot answer, nobody gets in. This is called failing closed.

**Tokens.** Before, one secret both created and checked tokens. If every service had it, every service could create a token for anybody. Now `core` signs with a private key, and the others check with the public key, which may be known to all.

## 4. Decisions

**Why split at all?** For this amount of traffic, the single application was the better choice: simpler, faster and easier to test. We split it to learn how. Good reasons in real life are teams that block each other, parts with very different load, or parts that must not fail together. The last one fits here.

**Why these five?** Things that change in one transaction stay together. That is why `core` is large: an alert, its history and its outbox entry must be saved together or not at all.

**Why a database for each service?** If two services share tables, nobody can change a table alone. Each service also has its own database user, which cannot even connect to the others. They share one PostgreSQL server to save memory.

**Why no Eureka and no Config Server?** Docker and Kubernetes already find services by name, and settings come from environment variables. Many older Spring Cloud projects use both, so know what they do.

**Why does live news use RabbitMQ and not Redis?** Services already need RabbitMQ to talk to each other. One tool fewer can now break live news.

**Why do forecasts expire in the queue after an hour?** If `core` was down for a day, an old forecast could open a false alert.

**Why a shared library?** Security rules must be the same everywhere. The price: a change in `common` means building all services again. Keep it small, and never put business rules there.

**Why did the loading of past weather stay in `core`?** It is one large batch job that writes to the tables of `core`. Sending three years of hours as messages would only add work.

## 5. Reading order

Under `backend/<service>/src/main/java/com/terrawatch/`:

| Step | File | What to look for |
|---|---|---|
| 1 | `compose.yaml` (main folder) | Who needs whom |
| 2 | `gateway`: `src/main/resources/application.yaml` | Routes, limits, breakers |
| 3 | `gateway`: `gateway/PathCheck`, `gateway/GatewayConfig` | Two problems that we found by testing |
| 4 | `common`: `messages/Events` and the records next to it | What services tell each other |
| 5 | `common`: `messages/EventSender`, `core`: `outbox/Outbox`, `outbox/OutboxRelay` | Sending safely |
| 6 | `core-client`: `coreclient/CoreClient` | Timeout, breaker, passing the token on |
| 7 | `common`: `security/SecurityConfig`, `core`: `identity/KeyConfig` | Checking and signing tokens |
| 8 | `core`: `internal/InternalController` | What only services may ask |
| 9 | `ingestion`: `ingestion/WeatherPoller`, `core`: `risk/WeatherMessages` | A forecast from start to end |
| 10 | `core`: `db/migration/V11__move_tables_to_services.sql` | Tables leave the old database |
| 11 | `backend/Dockerfile` | One build, five small images |
| 12 | `testing`: `testing/FakeCore`, `gateway`: `GatewayTests` (in `src/test`) | Testing a service without the others |

## 6. What only testing showed

- **The gateway kept calling an old address.** After `core` was created again, it had a new address, but Docker had told the gateway to remember the old one for ten minutes. Every page failed until we limited that to five seconds. Java itself remembers addresses for 30 seconds, so the other services needed a similar setting.
- **A door next to the gateway.** The gateway passed on `/api/../internal/keys`, because it starts with `/api`. A server behind it could read that as `/internal/keys`. The gateway now refuses such addresses. The internal key and Spring Security would have been two more barriers.
- **A missing key is not a wrong token.** When `core` was down, a service could not get the public key and answered with error 500. It now answers 503, "try again soon". A 401 would have been worse, because the browser would try to renew the session.
- **The default time limit is one second.** The gateway's circuit breaker would have stopped every answer from Claude.

## 7. Details worth knowing

- **Visitors can lie about their address.** The header `X-Forwarded-For` says who is behind a proxy, but anyone can send it. The gateway ignores it and writes the address it sees. Phase 8 adds an exception for our own web server.
- **Removing tables in two steps.** We dropped the moved tables at once. With real users, copy the data first, run both versions for a while, and drop the tables in a later release.
- **A new key after every start.** Without `JWT_PRIVATE_KEY`, `core` creates a new key when it starts. Browsers renew their tokens by themselves, so you notice nothing. On a server, set the key.
- **Kafka needs two addresses.** It tells its clients where to connect. Containers use `kafka:19092`, and programs on your computer use `localhost:9092`.
- **Recovery takes a moment.** After `notification` is back, live news can work a few seconds before chat, because the circuit breaker still waits. A message that fails in that time stays in the text box, so you can send it again. After a restart of `core`, we measured up to 42 seconds until chat worked again, including the start itself.
- **Memory.** Java would claim more than this Mac has, so each service has a small limit. The five services use about 1.3 GB, and everything together about 2 GB.

## 8. Known gaps

| Gap | Plan |
|---|---|
| Following one request through five logs is hard | Done in phase 8 |
| Run only one copy of `core`: two would both start the nightly job, and a starting copy marks running jobs as failed | Done in phase 8, two copies are safe |
| Nobody is told when a message lands in a failed queue | Done in phase 8 |
| Traffic between services is not encrypted, and one key opens all internal addresses | Accepted for one private network. Larger systems use mutual TLS |
| The assistant and notification need `core` for every chat and question | Accepted, because rights must be up to date |
| All images are built together, even for a small change | Accepted, see phase 8 |

## 9. Interview questions

1. When would you not use microservices?
2. What does an API gateway do?
3. How does a circuit breaker work?
4. How do you keep data consistent without a shared transaction?
5. How can a message be handled twice, and what do you do about it?
6. How do services know who the user is?
7. Why should services not share a database?
8. How do services find each other?

<details>
<summary>Short answers</summary>

1. For a small team or a new product whose boundaries are not clear yet. Start with a modular monolith. Moving a boundary inside one application is cheap, and between services it is expensive.
2. It is the single way in: routing, limits, timeouts, and hiding what must stay internal. It should not contain business rules.
3. Closed: calls pass and failures are counted. Open: calls fail at once. Half-open: after a pause, a few calls test whether it works again.
4. Each service saves its own data in its own transaction and tells the others with a message. The outbox makes sure that no message gets lost. The others are up to date a moment later, which is called eventual consistency. Longer processes use a saga, with steps that undo earlier ones.
5. The receiver finishes the work but fails before it confirms the message, so it gets it again. Give each message an ID and ignore known ones, or make the work safe to repeat.
6. The token travels with the request, and each service checks its signature with the public key. For work without a user, services use an identity of their own.
7. A change to a table can break a service you do not know about. The services can then no longer be changed or released on their own.
8. By name. Kubernetes and Docker have built-in name services. Eureka is an alternative where a platform does not offer this.

</details>

## 10. Practise

1. **Predict, then try.** Stop `notification`, simulate heat, and start it again. What happens to the email, and why?
2. **See the message.** Stop `assistant`, simulate heat, and open the queue `assistant.alert-changed` at <http://localhost:15672> (`terrawatch` / `terrawatch`).
3. **Open a circuit breaker.** Stop `assistant` and ask six questions quickly. Watch the browser's network tab: when do the answers get faster?
4. **Try to get in.** Which of these work, and what stops the others?

   ```bash
   curl -i localhost:8080/internal/keys
   curl -i --path-as-is localhost:8080/api/../internal/keys
   curl -i -H 'X-Internal-Key: only-for-local-development' localhost:8080/api/v1/sites
   ```

5. **Add a route.** Air quality could become a sixth service. Which messages would it send, and who would need them?
