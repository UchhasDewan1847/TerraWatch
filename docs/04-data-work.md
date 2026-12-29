# Phase 4: Data Work

**Goal:** load large amounts of data safely, so that a failure never loses or doubles anything.

**Skills:** Spring Batch, Spring Integration, Spring Shell, partitioned tables, reporting.

> **Since phase 7,** the backend is five services. Everything in this guide is in `core`. The [phase 7 guide](07-microservices.md) explains the split.

## 1. See it happen

Start everything as in phase 3. The first start updates your database by itself.

**Import old records**

1. Sign in at <http://localhost:5173> as `manager@demo.test`.
2. On the Import page, choose **Work sites** and upload `samples/sites.csv`. Four rows are added and two are rejected, with reasons.
3. Choose **Incidents** and upload `samples/incidents.csv`.
4. Open Reports and choose April 2024, when Bangladesh had a severe heatwave.

**Use the admin command line**, from the main folder in a third terminal:

```bash
./terrawatch-admin
```

```text
login operator@demo.test
jobs list
history load --from 2023-01-01
emails failed
exit
```

The password is `terrawatch-demo`. Type `help` to see every command. New sites have no past weather until you run `history load`.

**Use the drop folder.** Copy a CSV file into `backend/data/inbox/new/1/`, where `1` is the company's ID. Its name must start with `sites` or `incidents`. Within seconds it moves to `done` or `rejected`.

## 2. What we built

```text
CSV upload  ----+
Drop folder ----+--> csvImport job ----> sites, incidents
                                              |
Weather archive ---> historyLoad job --> weather_reading
                                              |
                     safetyReport job <-------+---- alerts
```

- **csvImport** checks and saves uploaded rows.
- **historyLoad** downloads past weather. It also runs every night at 01:30 UTC for the last 7 days.
- **safetyReport** runs by itself after the other two, because their results change the reports.

## 3. Spring Batch in five ideas

**1. Reader, processor, writer.** One reads a row, one checks it, one saves it.

**2. Chunks.** We save 50 rows per transaction. One transaction per row is slow. One for the whole file means an error in the last row undoes everything.

**3. Skip or stop.** A mistake in the file is skipped and reported with its line number. A technical problem, such as a full disk, stops the job. Skipping there would lose good rows.

**4. Restart.** Batch saves its position in the file in the same transaction as the rows. The two can never disagree, so a restart continues exactly after the last saved chunk.

**5. Partitions.** The weather job gives each site its own part with its own progress. If one site fails, the others still finish.

We tested this for real: we killed the application while it was loading four years of weather for three sites, then restarted the job. Every site had exactly 34,992 hours, with none missing and none doubled.

### Two layers of protection

| Layer | Protects against |
|---|---|
| Saved position | Reading rows again after a restart |
| Unique keys in the database | Uploading the same file twice, and mistakes in our own code |

Do not rely on the first layer alone. An operation that you can repeat without harm is called **idempotent**.

## 4. Other decisions

**Why a drop folder?** Many older systems can only write files. Spring Integration watches the folder, starts the import and moves the file. A file stays in `new` until it is safely stored, so a crash cannot lose it.

**Why does the CLI use the API?** It could connect to the database directly, but then it would bypass permissions and the audit log. This way there is one set of rules.

**Why a separate platform admin?** Someone must run jobs for all companies, but does not need to read their data. A company cannot create this role for itself.

**Why is `weather_reading` partitioned by year?** One site adds 8,760 rows a year. A query for one month then opens only one part, and removing an old year is instant. With our small amount of data you would not notice a difference; we do it to learn it.

**Why calculate reports in advance?** The page opens at once, however much data there is. The cost is that numbers can be a day old, so the page shows when they were calculated.

## 5. Reading order

Under `backend/core/src/main/java/com/terrawatch/`:

| Step | File | What to look for |
|---|---|---|
| 1 | `ImportTests` (in `src/test`) | `aFailedImportContinuesWhereItStopped` is the goal of this phase |
| 2 | `imports/ImportJob` | Chunk size, skip policy, reader |
| 3 | `imports/ImportRows`, `imports/SiteRows` | Checking, saving, reporting mistakes |
| 4 | `jobs/JobRunner`, `jobs/JobRecovery` | Start, restart, and cleaning up after a crash |
| 5 | `history/HistoryJob` | Partitions and retries |
| 6 | `imports/InboxFlow` | A Spring Integration flow |
| 7 | `reports/ReportCalculator` | Combining three modules without reading their tables |
| 8 | `cli/`, class `AdminCommands` | Spring Shell commands |

## 6. Details worth knowing

- **Newer than your last job.** Batch 6 renamed packages and starts jobs through `JobOperator`. In Boot 4, only `spring-boot-starter-batch-jdbc` stores progress in the database. The plain starter keeps it in memory, so a restart would not work.
- **Never start a job inside a transaction.** Batch must save its progress even when your work is rolled back.
- **A crash leaves a job "running" forever.** `JobRecovery` finds it within minutes and marks it as failed. A lock in PostgreSQL shows whether another copy still runs it (phase 8).
- **Months depend on the place.** 1 June in Dhaka starts while it is still 31 May in UTC. Reports use the site's own time zone.
- **Excel writes different CSV files.** In much of Europe it uses semicolons. We accept both, but refuse files that are not UTF-8, because guessing would damage names.
- **We delete the uploaded file** after a successful import. It can contain personal data.
- **Site names are now unique** within a company, because old incidents refer to a site by name.

### Reading the numbers with care

- Heat during an incident does not prove that heat caused it.
- The weather comes from a model for the area, not from a sensor at the site.
- The heat index is weak in dry heat. On 20 April 2024 it was 39 °C in Gazipur, but at 23% humidity that stays just below "danger". In full sun it would feel hotter.

## 7. Known gaps

| Gap | Plan |
|---|---|
| Two copies of the application would both run the nightly job | Done in phase 8, with locks in PostgreSQL |
| The import page asks for progress every second | Good enough: imports are rare and short |
| No screen lists single incidents | Not planned yet |
| Changing a site's alert level changes old months when they are recalculated | Would need a history of levels |
| No export of reports | Not planned yet |

## 8. Interview questions

1. How does Spring Batch know where to continue after a failure?
2. How do you choose a chunk size?
3. What is the difference between skip and retry?
4. What does idempotent mean, and how do you achieve it in an import?
5. When do you partition a job, and when a table?
6. When would you use Spring Integration instead of Spring Batch?
7. A nightly job failed at 3 a.m. What do you check?

<details>
<summary>Short answers</summary>

1. It saves the reader's position in its own tables, in the same transaction as each chunk.
2. Large enough to reduce commits, small enough that a rollback is cheap and memory and locks stay small. Start between 50 and 1,000, then measure.
3. Retry repeats an action because the problem may pass, such as a busy service. Skip leaves out an item because it will never work, such as a wrong date.
4. Doing it twice has the same result as once. Use a unique key with "insert if not there" or "insert or update".
5. A job, to work on independent parts at the same time or let them fail separately. A table, when it is very large and queries or deletions usually concern one part.
6. Integration connects systems and reacts to events, such as a new file. Batch processes a large, limited amount of data and can restart. Here, one starts the other.
7. The status and reason, whether it was the data or a system, what was already saved, and whether a restart is safe. Then restart it and check the result.

</details>

## 9. Practise

1. **Break an import yourself.** Open the database:

   ```bash
   docker compose exec postgres psql -U terrawatch -d terrawatch
   ```

   Make it refuse one site, then upload `samples/sites.csv`:

   ```sql
   create function fail() returns trigger language plpgsql
     as $$ begin raise exception 'practice failure'; end $$;
   create trigger practice before insert on site
     for each row when (new.name = 'Khulna Jute Mill') execute function fail();
   ```

   The import stops. The file has fewer than 50 rows, so nothing was saved. Remove the trigger and press **Continue**:

   ```sql
   drop trigger practice on site;
   drop function fail();
   ```

2. **Look at Batch's own tables.** Run `select step_name, status, read_count, write_count from batch_step_execution;`. Which rows belong to a restart?
3. **Add a column.** Let the incident import accept an optional `reported_by_role` column. Which files change?
