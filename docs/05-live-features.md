# Phase 5: Live Features

**Goal:** people see alerts, chat messages and earthquakes at once, and alerts keep working when one of the new parts is down.

**Skills:** Kafka, WebSockets with STOMP, MongoDB, Redis, caching, rate limits.

> **Since phase 7,** the backend is five services. Live news now travels through RabbitMQ instead of Redis. The reasons in this guide still hold, but read "RabbitMQ" where it says that Redis passes on live news. The [phase 7 guide](07-microservices.md) explains the split.

## 1. See it happen

Start everything as before. `docker compose up -d` now also starts Kafka, MongoDB and Redis. They need about 1.7 GB of disk space.

**Two browsers**

1. Sign in at <http://localhost:5173> as `manager@demo.test`, and in a private window as `supervisor@demo.test`. The password is `terrawatch-demo`.
2. Open the Alerts page in the private window.
3. As the manager, open Sites and press **Simulate heat at Gazipur Factory**. The alert appears in the other window by itself.
4. Press **Open chat** in both windows and write to each other. Watch for "is typing".
5. As the supervisor, press **I have seen this** and watch the manager's window.

**A new earthquake.** Real ones can take a while, so send a pretend one. Open the map, then run this in the main folder:

```bash
curl -u terrawatch:terrawatch -H 'content-type: application/json' -d @samples/practice-earthquake.json 'localhost:15672/api/exchanges/%2F/terrawatch.live/publish'
```

It is not saved, so it disappears when you close the notice.

## 2. What we built

```text
USGS --> EarthquakePoller --> Kafka topic "earthquakes"
              |                  |
        Redis: already           +--> store reader   --> PostgreSQL --> live news
        sent?                    +--> archive reader --> MongoDB (original data)

Alert, chat or earthquake changes
        --> LiveUpdates --> Redis --> every copy of the application --> browsers
```

| Tool | We use it for | If it is down |
|---|---|---|
| Kafka | The stream of earthquakes | No new earthquakes. They arrive after recovery |
| MongoDB | Chat messages, original USGS data | Chat shows an error and keeps your text. Alerts work |
| Redis | Live news between copies, login and chat limits, a cache | Slightly slower, and no limits. Alerts and chat work |
| WebSocket | Delivery to browsers | The page asks every 10 seconds instead |

We stopped each of these for real, and also started the application while all three stores were down.

## 3. Kafka in five ideas

**1. A log, not a queue.** RabbitMQ removes a message when it is done. Kafka keeps it, here for 7 days.

**2. Consumer groups.** Each group remembers its own position. Our two readers get every message and cannot slow each other down.

**3. Partitions and keys.** Kafka keeps order only inside a partition. We use the earthquake's ID as the key, so its revisions stay in order.

**4. At least once.** A message can arrive twice, for example after a crash. That is harmless here: saving the same revision again changes nothing.

**5. Replay.** A reader can go back and read everything again. Try `earthquakes replay` in `./terrawatch-admin`, signed in as `operator@demo.test`.

### When a message fails

| Problem | Example | What we do |
|---|---|---|
| It will pass | Database is down | Keep trying, however long it takes |
| It will never pass | Not valid JSON | Move it to the topic `earthquakes-dlt` and continue |

Mixing these up is a common mistake. Retrying a broken message forever blocks everything behind it. Setting messages aside during an outage loses the order and creates manual work.

## 4. Live updates

A WebSocket is a connection that stays open, so the server can speak first. STOMP adds topics to it, such as `/topic/alerts/5/chat`.

**Why does an alert message only say "something changed"?** The browser then loads its alerts through the normal API. The rules about who may see what stay in one place.

**Why does Redis sit in between?** With two copies of the application, the manager may be connected to one and the supervisor to the other. Redis passes each message to both.

**What if a message is lost?** Live delivery is not guaranteed. The page therefore loads its data again after every reconnect, and once a minute anyway. Anything that must arrive, such as the alert email, still goes through the outbox from phase 3.

**Why are chat messages sent with a normal request?** The sender needs a clear answer: saved, refused, or try again. Only delivery is live.

### Security

HTTP rules do not protect messages inside an open connection, so we check them ourselves:

- The browser sends its access token in the first message. The token is never in the address, because addresses end up in log files.
- A topic is closed unless a rule opens it. Each module provides the rule for its own topics.
- Browsers may only send to `/app/...`, never straight to a topic. Otherwise anyone could fake an alert.
- The connection closes when its token expires. The browser gets a new token and reconnects.
- Only our own website may connect. Browsers do not apply this protection to WebSockets by themselves.

## 5. Other decisions

**Why MongoDB for chat?** Messages are read by alert, in order, and never joined with other tables. PostgreSQL would also do this well. We use MongoDB to learn it, and should say so if asked. The original USGS data fits better: it has many fields, and USGS can add more.

**Why limit logins by email and address together?** If we counted only by email, a stranger could lock you out by typing wrong passwords. Five attempts are allowed in 15 minutes, and signing in resets the count.

**Why switch the limits off when Redis is down?** Someone who must confirm a heat alert should not be stopped by a broken counter. For a bank, the opposite choice could be right.

**Why cache the heat outlook?** Every open Sites page asks for it, but it changes only with a new forecast. A new forecast removes the old value after the commit. If we removed it earlier, another request could store the old value again.

## 6. Reading order

Under `backend/<service>/src/main/java/com/terrawatch/`. The service follows each step:

| Step | File | What to look for |
|---|---|---|
| 1 | `EarthquakeStreamTests`, `LiveConnectionTests`, `ChatTests` (in `src/test`) | The behaviour of this phase in plain sentences |
| 2 | `ingestion/EarthquakePublisher` (`ingestion`) | Remembers only what Kafka has confirmed |
| 3 | `hazards/EarthquakeStream` (`core`) | Topics, retries, dead letters |
| 4 | `hazards/EarthquakeStoreReader` (`core`), `ingestion/EarthquakeArchiveReader` (`ingestion`) | Two groups on one topic |
| 5 | `messages/LiveUpdates` (`common`), `live/LiveRelay` (`notification`) | Sending after the commit, through RabbitMQ |
| 6 | `live/LiveSecurity`, `live/CompanyTopics` (`notification`) | Who may connect and listen |
| 7 | `chat/ChatService`, `chat/ChatRepository` (`notification`) | Safe repeats, pages |
| 8 | `limits/RateLimiter` (`common`), `risk/CacheConfig` (`core`) | Redis with a short script, and as a cache |
| 9 | `frontend/src/live/LiveProvider.tsx` | Reconnecting and renewing the token |

## 7. Details worth knowing

- **Newer than your last job.** Kafka 4 runs without ZooKeeper. Spring Boot 4 has its own starter, `spring-boot-starter-kafka`.
- **A default can break other code.** WebSockets bring their own schedulers, and Spring Boot then stops creating its usual one. `SchedulingConfig` puts it back.
- **"Optional" must be tested.** Our first version refused to start without Redis, although it needs Redis only for extras. We found this only by stopping Redis and starting the application.
- **Waiting can be worse than failing.** The Redis client waits for a lost connection by default. One chat message took 2.3 seconds during an outage. Now commands fail at once, and it takes less than 0.1 seconds.
- **Count and expiry belong together.** Two separate Redis commands could leave a counter that never expires. A small script runs both as one step.
- **Pages by position, not by number.** Older chat messages are loaded "before this message". New messages then cannot shift the pages.
- **Sending twice stores once.** The browser gives each message an ID, and MongoDB has a unique index on it.

## 8. Known gaps

| Gap | Plan |
|---|---|
| After a role change, an open connection keeps the old rights for up to 15 minutes, like the API | Accepted, because the token is short-lived |
| Nobody is told when a message lands in `earthquakes-dlt` | Done in phase 8 |
| The local Kafka, Redis and MongoDB are not set up for a real server: Kafka and Redis have no password | Done in phase 8 for Redis. Kafka can only be reached by our own containers |
| Behind a proxy, all users seem to share one address, which would affect the login limit | Done in phase 7: the gateway passes on the real address and ignores forged ones |
| Chat messages are kept forever | Needs a decision on how long |

## 9. Interview questions

1. What is the difference between Kafka and RabbitMQ, and when do you use each?
2. How does Kafka keep messages in order?
3. What is a consumer group?
4. How do you handle a message that always fails?
5. How do you secure a WebSocket?
6. How do WebSockets work with several copies of an application?
7. What can go wrong when you remove a cache entry inside a transaction?
8. When would you choose MongoDB over PostgreSQL?

<details>
<summary>Short answers</summary>

1. Kafka is a stored log: many readers, replay, order per key. RabbitMQ is a queue: each job goes to one worker, with retries per message. Use Kafka for streams of facts and RabbitMQ for tasks.
2. Only inside a partition. Messages with the same key go to the same partition.
3. Readers that share the work. Each partition belongs to one member of the group. Different groups each get everything.
4. Decide whether it can ever succeed. If not, move it to a dead-letter topic, tell someone and continue.
5. Check the origin and the token when connecting, check every subscription and message, and end the connection when the token expires.
6. Each copy only knows its own connections, so a shared channel such as Redis or a message broker passes messages to all copies.
7. Another request can read the old row before the commit and put it back in the cache. Remove the entry after the commit, and add an expiry time as a safety net.
8. When data is read as whole documents, its shape varies and you rarely need joins. For connected business data, PostgreSQL is usually the better start.

</details>

## 10. Practise

1. **Break it yourself.** Stop one service, use the page, then start it again. Which messages do you see with `docker compose logs -f`?

   ```bash
   docker compose stop redis
   docker compose start redis
   ```

2. **Look at the stored data:**

   ```bash
   docker compose exec mongodb mongosh -u terrawatch -p terrawatch --authenticationDatabase admin terrawatch
   ```

   Run `db.earthquake_original.findOne()` and `db.chat_message.find()`.
3. **Watch Redis work.** Run `docker compose exec redis redis-cli monitor`, then sign in with a wrong password and write a chat message.
4. **Add a third reader** with its own group that logs earthquakes above magnitude 6. You should not have to change any existing class.
