# Phase 8a: Operations

**Goal:** notice problems before users do, update without interruption, and get the data back when something is lost.

**Skills:** Prometheus, Grafana, alert rules, tracing with OpenTelemetry, Docker Compose on a server, backups, Kubernetes, running several copies of a service.

The second half of phase 8, GitHub and AWS, is in [09-aws.md](09-aws.md).

## 1. See it happen

Start everything with monitoring. It needs about 400 MB more memory.

```bash
docker compose -f compose.yaml -f compose.monitoring.yaml up -d --build
cd frontend && npm run dev
```

| Page | Address | Shows |
|---|---|---|
| Grafana | <http://localhost:3000> (`terrawatch` / `terrawatch`) | Dashboard |
| Prometheus | <http://localhost:9090> | Numbers, and the state of each alert rule |
| Alertmanager | <http://localhost:9093> | Alerts that are active now |
| Jaeger | <http://localhost:16686> | The way of one request through all services |
| Mailpit | <http://localhost:8025> | Emails, also those from Alertmanager |

**Follow one click through four services**

1. Sign in as `manager@demo.test` with `terrawatch-demo`, and press **Simulate heat at Gazipur Factory**.
2. Open Jaeger, choose the service `gateway`, and search.
3. Open the trace of the click. You see the request, the saved outbox message, the email and the work of the assistant.

**Cause an alarm**

1. `docker compose stop notification`
2. In Prometheus, open **Alerts**. `ServiceDown` waits for two minutes, because a normal restart is no reason to wake anyone.
3. The email arrives in Mailpit.
4. `docker compose start notification`

**Test the alert rules** without waiting for a real problem:

```bash
docker run --rm -v "$PWD/infra/monitoring:/rules" -w /rules --entrypoint promtool prom/prometheus:v3.17.0 test rules alerts_test.yml
```

`infra/check.sh` does this and checks all other files in `infra` too.

**Two copies in Kubernetes** (OrbStack, about 3 GB of memory):

```bash
infra/kubernetes/local/start.sh
kubectl -n terrawatch get pods
kubectl -n terrawatch rollout restart deployment/core   # an update, while you use http://localhost
infra/kubernetes/local/start.sh stop
```

This starts the website, the gateway and `core`. Chat, emails and the assistant do not run there, to save memory.

## 2. What we built

```text
Every service --- numbers, every 15 seconds ---> Prometheus --> Grafana
      |                                              |
      |                                              +--> Alertmanager --> email
      +--------- traces ---> Jaeger

A server:  internet --> web (Caddy: HTTPS, website) --> gateway --> services --> databases
```

| Part | Where |
|---|---|
| Numbers of our own | `core`: `operations/HealthNumbers` |
| Alert rules and their tests | `infra/monitoring` |
| Settings for a server | `compose.prod.yaml` |
| Install, go back, back up, restore | `infra/server` |
| Kubernetes | `infra/kubernetes` |

## 3. Ideas explained

**Numbers, logs, traces.** Numbers tell you *that* something is wrong. Traces show *where*. Logs explain *why*.

**Alert on what hurts people.** A busy processor hurts nobody. An old forecast does, because nobody would notice new heat. Our urgent rules all answer one question: could a worker miss a warning?

**A trace has to survive the outbox.** A trace normally ends when a message waits in a table. So we save the trace ID with the message, and the sender continues it.

**Three questions to a container.** Kubernetes asks: *Have you started? May I send you visitors? Must I restart you?* The last answer must never depend on the database. Otherwise a slow database would make Kubernetes restart every service, and that repairs nothing.

**Locks for jobs.** With two copies of `core`, a job must run once. While a job runs, its copy holds a lock in PostgreSQL. If the copy dies, its connection closes and the lock is gone. The other copy then knows that the job is dead, and marks it as failed so it can start again.

**Going back.** A new version can only be replaced by the old one if the old one still understands the database. So first add, and remove only in a later release, when nothing uses the old column any more. This is called expand and contract.

## 4. Decisions

**Why Compose on the server, and not Kubernetes?** One server is enough for this project. Kubernetes is worth it with several servers, many teams, or load that changes a lot. We have files for it, and tested the most important part locally.

**Why are the databases not in Kubernetes?** They need care that Deployments do not give: ordered updates, backups, moving disks. Companies often use a managed service instead.

**Why does the server create its own passwords?** Then they never pass through GitHub or your computer. `deploy.sh` creates them once, and `compose.prod.yaml` refuses to start if one is missing.

**Why does the gateway answer health questions on another port?** The numbers tell an attacker much about a system. The public port does not have them.

## 5. Reading order

| Step | File | What to look for |
|---|---|---|
| 1 | `infra/monitoring/alerts.yml`, `alerts_test.yml` | What is worth an email |
| 2 | `core`: `operations/HealthNumbers` | Numbers about people, not computers |
| 3 | `common`: `messages/Traces`, `core`: `outbox/OutboxRelay` | A trace that waits in a table |
| 4 | `core`: `jobs/JobLocks`, `jobs/JobRecovery` | Two copies, one job |
| 5 | `gateway`: `gateway/VisitorAddress` and its test | Whom to believe |
| 6 | `compose.prod.yaml` | What changes on a server |
| 7 | `infra/server/deploy.sh`, `backup.sh`, `restore.sh` | Order of the steps, and what happens after a failure |
| 8 | `infra/kubernetes/base/java.yaml`, `core.yaml`, `network.yaml` | Probes, copies, who may call whom |
| 9 | `infra/kubernetes/local/kustomization.yaml` | What differs between clusters |

## 6. What only testing showed

We ran the server setup on this Mac, with four versions. Two of them were broken on purpose.

- **The restore did not work.** Backups were made without errors, but PostgreSQL refused to load one over the existing tables of past weather. In a real emergency we would have found out too late. `restore.sh` now loads everything into new databases first, and swaps them only if that worked. A damaged file changes nothing. Restoring took 29 seconds with little data.
- **A broken version could count as working.** `deploy.sh` cut Docker's output with `| tail`, and in a shell the result of a pipe is that of its last command. The failure of the email service was lost. Now it returns to the old version.
- **All visitors had one address.** Behind the web server, `core` saw everybody as the same visitor. A few wrong passwords from one person would have locked out others. The gateway now believes the address that our own web server reports, and only that.
- **"No active alerts", while there was one.** The page with work sites sent one request per site. With 120 sites it reached the request limit of the gateway. The alert list was then refused too, and the page showed old, empty data as if it were true. Now one request loads all sites, and after an error the page no longer claims that all is quiet.
- **Going back takes time.** With a broken `core`, it took almost two minutes from the start of the update until the old version was back, and the application was not available for part of that.

In Kubernetes, with a visitor who asked about seven times per second:

| Event | Requests | Failed |
|---|---|---|
| Update of both copies of `core` | 475 | 0 |
| The busy copy is killed, first try | 163 | 0 |
| The busy copy is killed, second try | 162 | 1 |

In the first test we had killed the copy that nobody was using. The result looked perfect and proved nothing. Always check that a test could have failed.

## 7. Details worth knowing

- **Two copies do not always share the work.** Kubernetes spreads connections, not requests. The gateway keeps its connections open, so with little traffic one copy may get everything.
- **A read-only file system** stops an attacker from leaving programs behind. `core` needed one writable folder for imports. Each copy has its own, so use the upload page in a cluster, not the drop folder.
- **No processor limit.** Java needs much of it while starting. With a limit, starting takes far longer.
- **Automatic copies** (HorizontalPodAutoscaler) need a metrics server. OrbStack has none, so `kubectl get hpa` shows `<unknown>`, and we could not test this.
- **Traces are kept in memory** and are gone after a restart of Jaeger. `TRACING_SHARE=0.1` follows only every tenth request.
- **Images are scanned** for critical security holes before a release. `infra/server/accepted-holes.yaml` lists the exceptions, each with a reason.

## 8. Known gaps

| Gap | Plan |
|---|---|
| Monitoring runs on the server that it watches. If the server is down, nobody gets an email | Use a service outside, for example one that opens the website every minute |
| An update stops each service for up to a minute, because the server runs one copy of each | Accepted. Two copies need more memory or Kubernetes |
| Logs stay on the server, 30 MB per service | A log collector such as Loki |
| Data since the last nightly backup can be lost | A managed database can go back to any minute |
| Only `core` was tested with two copies | Test each service before you give it two |
| In a real cluster, HTTPS and passwords need a solution that fits it, for example cert-manager and a secret store | When there is such a cluster |

## 9. Interview questions

1. What is the difference between metrics, logs and traces?
2. What makes a good alert?
3. Liveness or readiness: what is the difference?
4. How do you update without interruption?
5. How do you undo a release when the database has changed?
6. Two copies run the same scheduled job. What can you do?
7. How do you know that a backup is good?
8. When is Kubernetes the wrong choice?

<details>
<summary>Short answers</summary>

1. Metrics are numbers over time, cheap to store, good for alerts. Logs are single events with details. A trace connects the steps of one request across services.
2. It reports harm to users, someone can act on it, and it says what to do first. It waits long enough to ignore a normal restart.
3. Readiness decides whether a copy gets traffic. Liveness decides whether it is restarted. Liveness must not check other systems.
4. Start new copies, wait until they are ready, then stop the old ones, which first finish their requests. Both versions run together for a while, so both must work with the same database.
5. Do not remove or rename in the release that stops using something. Add first, move the data, and remove one release later. Then the previous version still works.
6. A lock in a shared place, a scheduler that starts it once, or work that is safe to do twice. Think about what happens when the holder of the lock dies.
7. Restore it regularly and check the data. A backup without errors proves little.
8. For one small application and a small team. It brings its own updates, costs and mistakes.

</details>

## 10. Practise

1. **Predict, then try.** Stop `ingestion`. Which alerts come, in which order, and when?
2. **Write a rule.** Warn when nobody has confirmed an alert for an hour. The number is `terrawatch_alerts_unconfirmed`. Write its test first.
3. **Break the network rules.** In Kubernetes, call `core` from the website: `kubectl -n terrawatch exec deployment/web -- wget -qO- -T3 http://core:8081/actuator/health`. Which rule stops it?
4. **Compare the probes.** Stop RabbitMQ while Kubernetes runs. Does `core` restart? Should it?
