# TerraWatch: Project Plan

Status: all 8 phases built, 2026-12-29. Still open: the first real run on GitHub and AWS, which needs your accounts ([09-aws.md](09-aws.md))

## 1. What we are building

TerraWatch collects live natural hazard data, works out which places are at risk, and makes sure the right person sees the warning.

Its main feature is **WorkSafe**: heat-risk alerts for companies with workers on site, aimed first at Bangladesh and Europe. Forecasts often exist but do not reach the people who need them, so a WorkSafe alert must be confirmed by a person. If nobody confirms, it escalates.

**Purpose of the project:** relearn and extend the skills expected of a Spring Boot developer with about three years of experience.

**Limit:** this is a learning project. It is not an official warning system, and its heat-risk values are estimates from weather data. Do not rely on it for real safety decisions.

## 2. Users and roles

| Role | Can do |
|---|---|
| Visitor | See the public hazard map |
| Supervisor | See their sites, confirm alerts, use alert chat |
| Safety manager | Manage sites, supervisors and escalation rules; see reports |
| Company admin | Manage the company's users |
| Platform admin | Manage data sources, rerun jobs, replay failed messages |

A company must never see another company's data. We test this rule explicitly.

## 3. Features

### Must have
- Live earthquake feed and map
- Search by magnitude, time and distance from a place
- Accounts, roles, companies and work sites
- Hourly heat-risk forecast per site
- Alerts by email and live dashboard
- Confirm, escalate and record every alert

### Should have
- CSV import of old site and incident records
- Chat room for each active alert
- Nightly and monthly safety reports
- Air quality for each site
- Plain-language alert text in Bangla and English
- Temperature prediction, compared with a simple baseline

### Could have
- River flood forecasts
- Unusual-reading detection
- Question answering over safety guidance
- Space weather

### Not in this project
- Mobile app, SMS, payments, factory sensors
- Earthquake prediction: nobody can do this reliably

## 4. The main flow

1. The ingestion module fetches a forecast for each site.
2. The risk module calculates a heat-risk level for each hour.
3. If the level crosses the site's threshold, an alert opens. One risk period creates one alert, not one per hour.
4. The supervisor is notified by email and on the dashboard.
5. The supervisor confirms, and the alert is marked as acknowledged.
6. If nobody confirms in time, the next contact is notified.
7. Every step is saved for the safety report.

Alert states:

```text
OPEN -> NOTIFIED -> ACKNOWLEDGED -> CLOSED
            |
            +-> ESCALATED -> ACKNOWLEDGED -> CLOSED
```

An alert also closes, marked as unconfirmed, if the risk period ends before anyone responds.

## 5. Data sources

All were tested without an API key on 2026-12-28.

| Source | Gives us | Notes |
|---|---|---|
| USGS Earthquakes | Live and historical quakes | Quakes get revised, so we update as well as insert |
| Open-Meteo Weather | Forecast and hourly history | Free tier is for non-commercial use |
| Open-Meteo Air Quality | PM2.5, PM10, AQI | Model estimates, not always a local sensor |
| Open-Meteo Flood | River flow | Grid point must sit on the river's main channel |

Every source can be slow, down or wrong. We use timeouts, retries, caching and a "last updated" time on screen.

## 6. Architecture

We started with a **modular monolith**: one application with strict internal boundaries. In phase 7 we split it into five services, once the boundaries had proved themselves.

```text
React app
    |
    v
gateway                the only way in
    |
    v
core, ingestion, notification, assistant
    |-- identity       users, companies, roles
    |-- sites          work sites, contacts, thresholds
    |-- ingestion      external data feeds
    |-- hazards        quakes, weather, air quality
    |-- risk           heat-risk calculation
    |-- alerts         alert states, escalation
    |-- notification   email
    |-- live           live connections to browsers
    |-- chat           alert chat rooms
    |-- limits         limits on logins and messages
    |-- history        past weather
    |-- incidents      accident records
    |-- imports        CSV files, drop folder
    |-- reports        monthly safety reports
    |-- jobs           starting and restarting batch jobs
    |-- assistant      answers and alert texts from Claude
    |-- prediction     our own temperature prediction
    |-- ml             client for the Python service
```

Modules talk through public interfaces or events, and services through messages or HTTP. Nobody reads the tables of another.

### Services

| Service | Contains | Reason to separate |
|---|---|---|
| gateway | Routing, rate limits | Single entry point |
| core | identity, sites, hazards, risk, alerts, history, incidents, imports, reports, jobs | Strong shared transactions |
| ingestion | ingestion | Outside failures stay contained |
| notification | notification, live, chat | Holds many open connections |
| assistant | LLM features, prediction client | Slow, costly calls |

### Which tool does what

| Tool | Job | Why this one |
|---|---|---|
| PostgreSQL | Business data, readings, text search by meaning (pgvector) | Transactions and relations |
| MongoDB | Raw feed payloads, chat messages | Flexible document shapes |
| Redis | Rate limits, cache | Fast, short-lived data |
| Kafka | Stream of earthquakes | Several readers, replay |
| RabbitMQ | Emails, forecasts, live news and other messages between services | Per-job retry and dead-letter queue |
| Python service | Temperature prediction, text vectors | The best tools for this are in Python |
| Claude | Answers from the guidance, alert texts | Optional. Everything works without it |

Our data volume does not require Kafka. We include it to learn it, and should say so if asked.

## 7. First database design

| Table | Main columns |
|---|---|
| company | id, name, country |
| app_user | id, company_id, email, password_hash, role |
| site | id, company_id, name, latitude, longitude, timezone, heat_threshold |
| site_contact | site_id, user_id, escalation_order |
| earthquake | id, source_id, magnitude, depth_km, latitude, longitude, occurred_at, source_updated_at |
| weather_reading | site_id, reading_time, temperature_c, humidity, heat_index_c, level |
| incident | id, company_id, reference, site_id, occurred_at, type, lost_days |
| data_import | id, company_id, type, file_name, added, already_there |
| site_report | site_id, month, hot_hours, alerts, incidents |
| risk_forecast | id, site_id, forecast_hour, level, heat_index_value, rule_version |
| alert | id, site_id, hazard_type, state, starts_at, ends_at, version |
| alert_event | id, alert_id, type, user_id, created_at |
| alert_message | alert_id, english, bangla, and the facts it was written for |
| guidance_passage | id, content, metadata, embedding |
| prediction_run, prediction_hour | site_id, first_hour, scores; hour, temperature_c, low_c, high_c |
| outbox_event | id, type, payload, created_at, published_at |

Rules that matter:

- `earthquake.source_id` is unique, which prevents duplicates.
- `alert.version` supports optimistic locking, so two people cannot confirm at once without us noticing.
- Times are stored in UTC and shown in the site's timezone.
- `weather_reading` grows fastest, so it is where we practise indexing and partitioning.

## 8. First API design

| Method and path | Purpose |
|---|---|
| `GET /api/v1/earthquakes` | Search with filters and pages |
| `GET /api/v1/earthquakes/{id}` | One earthquake |
| `POST /api/v1/auth/login` | Sign in |
| `GET`, `POST /api/v1/sites` | List or add sites |
| `GET /api/v1/sites/{id}/risk` | Hourly risk forecast |
| `GET /api/v1/alerts` | List alerts |
| `POST /api/v1/alerts/{id}/acknowledge` | Confirm an alert |
| `GET`, `POST /api/v1/alerts/{id}/messages` | Read or write in an alert's chat |
| `GET /api/v1/alerts/{id}/message` | Text for the team in English and Bangla |
| `POST /api/v1/questions` | Ask about the safety guidance |
| `GET /api/v1/sites/{id}/prediction` | Our temperature prediction and its score |
| `/ws` | Live connection (WebSocket) |

Errors use the standard Problem Details format.

## 9. Technology versions

Checked against start.spring.io on 2026-12-28.

| Technology | Version |
|---|---|
| Java | 21 |
| Spring Boot | 4.2.1 |
| Spring Cloud | 2026.0.1 |
| Spring AI | 2.1.1 |
| Spring Shell | 4.0.4 |
| Spring Modulith | 2.2.0 |

If your last job used Spring Boot 2 or 3, some things will look different. Each phase document points out the changes it touches.

## 10. Roadmap

Every phase ends with something that works and can be shown.

| Phase | We build | Main skills | Done when |
|---|---|---|---|
| 1. Foundations | Earthquake feed and search API | Core, MVC, JPA, Flyway, scheduling, tests | Live quakes are saved without duplicates and can be searched |
| 2. Users and screens | Login, sites, React map | Security, JWT, React, TypeScript | A supervisor sees only their company's sites |
| 3. WorkSafe | Heat risk, alerts, email | Transactions, locking, AOP, RabbitMQ | An unconfirmed alert escalates by itself |
| 4. Data work | History load, CSV import, reports, admin CLI | Batch, Integration, Shell | A failed import can restart without duplicates |
| 5. Live features | Event stream, live map, alert chat | Kafka, WebSockets, MongoDB, Redis | Two browsers chat and see alerts live |
| 6. AI | Alert text, Q&A, temperature prediction | Spring AI, RAG, time series | Prediction is scored against the baseline |
| 7. Microservices | Split into five services | Spring Cloud, outbox, circuit breakers | Alerts still work when the assistant service is down |
| 8. Operations | Monitoring, Kubernetes, CI/CD, AWS | Prometheus, Grafana, tracing, AWS | A push to main is tested and deployed |

Air quality fits after phase 3. Floods and space weather are optional extras.

Testing, Git, Docker and documentation run through every phase.

## 11. Working within 8 GB of memory

- Start only the containers the current phase needs, using Docker Compose profiles.
- Set a memory limit on every container.
- Do not run Kafka, a local LLM and Kubernetes at the same time.
- Use a hosted model for LLM features, or a very small local one.
- Run only two or three services in local Kubernetes.

## 12. AWS cost safety

- Create a billing alert before anything else.
- Never use the root account for daily work, and never commit keys.
- Use one small server for the main deployment.
- Create EKS only for a short exercise, then delete it. It bills by the hour, even when idle.

## 13. How we work

For each phase:

1. Claude builds and tests it.
2. Claude writes the phase document.
3. You read the code in the suggested order and commit it.
4. You ask about anything unclear, and try the practice exercise.

Each phase document covers concepts, decisions, how to run it, common mistakes and interview questions.

## 14. Decisions made on the way

| Decision | Choice | Phase |
|---|---|---|
| Prediction model in Python or Java | Small Python service | 6 |
| Hosted or local LLM | Hosted (Claude), and optional | 6 |
| Finding services and settings | Docker names and environment variables, no Eureka or Config Server | 7 |
| Signing tokens | A key pair: only core can sign, everyone can check | 7 |
| Databases | One per service, on the same server | 7 |
| Live news between copies | RabbitMQ instead of Redis | 7 |
| Server | One EC2 server with Docker Compose. Kubernetes files are tested locally | 8 |
| Signing in to AWS from GitHub | A short-lived token for each run, no stored key | 8 |
| Two copies of core | Locks in PostgreSQL make each job run once | 8 |
