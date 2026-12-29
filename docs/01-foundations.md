# Phase 1: Foundations

**Goal:** save live earthquakes without duplicates, then search them.

**Skills:** dependency injection, configuration, REST, JPA, transactions, Flyway, scheduling, testing.

> **Since phase 7,** the backend is five services. This guide describes the first version. The steps below still start everything. The [phase 7 guide](07-microservices.md) explains the split.

## 1. How the pieces fit

```text
USGS feed
   |  every 60 seconds
   v
EarthquakePoller -> UsgsClient          (ingestion module)
   |
   v
EarthquakeService -> EarthquakeRepository -> PostgreSQL   (hazards module)
   ^
   |
EarthquakeController <- your browser
```

`ingestion` knows about USGS. `hazards` knows about earthquakes. Only `EarthquakeService`, `EarthquakeReport` and `RecordResult` are public, so other modules cannot touch the database entity. `ModularityTests` checks for forbidden access and circular dependencies.

## 2. Run it

Open OrbStack first. From the project's main folder:

```bash
docker compose up -d --build   # start everything. The first time takes several minutes
cd backend
./mvnw test                    # run the tests
```

Then open <http://localhost:8080/api/v1/earthquakes>. Earthquakes appear a few seconds after the first start.

When you finish for the day, run `docker compose stop` from the main folder. Your data is kept.

The database uses port **5433**, because PostgreSQL 16 is already installed on this Mac and uses 5432.

## 3. Concepts to refresh

**Dependency injection.** Classes receive what they need through the constructor. Spring creates and connects them. With one constructor, `@Autowired` is unnecessary.

**Entity states.** An entity loaded inside a transaction is *managed*. If you change it, Hibernate writes the change at commit, without a call to `save`. This is called dirty checking, and `recordAll` relies on it.

**Transactions.** `@Transactional` makes the whole method succeed or fail together. It works through a proxy, so calling the method from inside the same class skips it. By default it rolls back on unchecked exceptions only.

**Flyway.** SQL files create and change the schema, in order. Never edit a migration that has run elsewhere: add a new one. Hibernate is set to `validate`, so it checks the schema and never changes it.

**Scheduling.** `fixedDelay` waits for one run to finish before counting to the next, so slow runs cannot overlap.

**Idempotency.** Doing something twice has the same result as doing it once. We fetch the past day's quakes every minute, so almost everything we receive has been seen before.

## 4. Reading order

Paths are under `backend/<service>/src/main/java/com/terrawatch/`. The service is `ingestion` for steps 1 and 2, `common` for step 9 and `core` for the rest. Follow one earthquake through the code:

| Step | File | What to look for |
|---|---|---|
| 1 | `ingestion/EarthquakePoller` | `@Scheduled` starts everything, every 60 seconds |
| 2 | `ingestion/UsgsClient` | `RestClient` downloads the feed |
| 3 | `hazards/UsgsMessage` | JSON becomes an `EarthquakeReport` |
| 4 | `hazards/EarthquakeService` | `recordAll` decides: insert, update or skip |
| 5 | `hazards/EarthquakeRepository` | Queries that Spring Data writes for us |
| 6 | `hazards/Earthquake` | The entity, one row in the table |
| 7 | `hazards/EarthquakeController` | The API |
| 8 | `hazards/EarthquakeSpecifications` | Search filters become SQL conditions |
| 9 | `web/ApiExceptionHandler` | Clear messages for bad input |

Then read the tests. Their names describe the rules of the system.

## 5. How the important code works

### Saving without duplicates: `recordAll`

1. Collect every `sourceId` in the list.
2. Load the ones we already have, with **one** query, into a map.
3. For each report:
   - not in the map: insert it
   - in the map, and the report is newer: update it
   - otherwise: leave it alone
4. Return the three counts.

Why it is built this way:

- **One query, not hundreds.** Checking each report separately would be the N+1 problem.
- **No `save` for updates.** The loaded entity is managed, so dirty checking writes the change.
- **New earthquakes go into the map too**, so a repeat in the same list becomes an update, not a duplicate.
- **The unique constraint stays.** If two copies of the application insert the same quake at once, only the database can stop it. One poll then fails and rolls back, and the next one succeeds.

### Searching

| Parameter | Meaning |
|---|---|
| `minMagnitude` | At least this strong. Quakes with no magnitude are left out |
| `from`, `to` | Time range. Includes `from`, excludes `to` |
| `latitude`, `longitude`, `radiusKm` | Distance from a place. All three are needed |
| `page`, `size` | Page number from 0, and up to 100 per page |

Try these while the application is running:

```bash
curl "localhost:8080/api/v1/earthquakes?minMagnitude=4.5"
curl "localhost:8080/api/v1/earthquakes?latitude=23.81&longitude=90.41&radiusKm=1500"
curl "localhost:8080/api/v1/earthquakes?latitude=23.81"
```

The last one is wrong on purpose, to show the error message.

All filters are optional, so there are many combinations. A `Specification` adds a condition only when its filter is present, which avoids writing a query for each combination.

Distance search works in two steps. A latitude range first removes most rows cheaply, using an index. The haversine formula then calculates the exact distance for the rest.

## 6. Decisions we made

| Decision | Reason |
|---|---|
| Service returns counts | Makes each poll easy to log and test |
| Poll the past-day feed | A short outage loses nothing |
| Page size capped at 100 | One request cannot load the whole table |
| Tests never call the real USGS | They must pass offline and give the same result every time |
| Tests use real PostgreSQL | An in-memory database can hide real problems |
| API returns `EarthquakeResponse`, not the entity | The database can change without breaking clients |

## 7. Spring Boot 4 changes you may notice

- `spring-boot-starter-web` is now `spring-boot-starter-webmvc`.
- `RestClient` has its own starter. It is the modern choice over `RestTemplate`.
- Test support is split by feature, so some test imports have moved.
- Jackson 3 is the default, with packages under `tools.jackson`.

## 8. Common mistakes

- Querying inside the loop, which runs hundreds of queries every minute.
- Comparing magnitudes to detect a change, instead of the source's update time.
- Mixing up latitude and longitude: GeoJSON puts longitude first.
- Assuming magnitude is always present. It can be missing.

## 9. Interview questions

1. What is the difference between `save` and dirty checking?
2. Why might `@Transactional` have no effect on a method?
3. What is the N+1 query problem, and how do you find it?
4. How would you make this safe with two copies of the application running?
5. Why use Flyway instead of `ddl-auto: update`?
6. What is the difference between `fixedRate` and `fixedDelay`?

Try answering them aloud before opening the answers.

<details>
<summary>Short answers</summary>

1. `save` hands an entity to Hibernate. Dirty checking makes Hibernate write changes to entities it already manages, without `save`.
2. The method was called from inside the same class, so the call skipped the proxy. A private method has the same problem.
3. One query loads a list, then one more runs for each item. Find it by logging SQL or counting queries in a test. Fix it by loading everything needed at once.
4. The unique constraint already prevents duplicates. To avoid failed polls, let only one copy run the job by using a shared lock, or use PostgreSQL's `INSERT ... ON CONFLICT`.
5. Flyway changes are reviewed, ordered and repeatable. `ddl-auto: update` guesses, and cannot handle renames or move data.
6. `fixedRate` measures from the start of each run, `fixedDelay` from the end.

</details>

## 10. Practise

To check you understood it, delete the body of `recordAll` and rewrite it until `EarthquakeServiceTests` passes. Commit first, so you can get the original back.
