# REST API Performance Report

## 1. Objective and hypothesis

**Objective.** Measure the REST API of Project Library, apply exactly one technique, and measure it again under the same conditions. The primary request is `GET /books`.

**Hypothesis** (formulated after the baseline). Paginating `GET /books` reduces its p95 latency at concurrency 50 by at least 20 %, from 4424 ms to 3539 ms or less, and reduces the response bytes by about 99 %.

## 2. Environment

| Item | Value |
|---|---|
| OS | Windows 11 Home Single Language, 10.0.26100 |
| CPU | AMD Ryzen 7 5800H, 8 cores, 16 logical processors |
| RAM | 13.9 GiB usable |
| Java | Amazon Corretto 22.0.2 |
| Gradle | 9.7.1 |
| JVM flags | `-Xms512m -Xmx512m` |
| Javalin | 7.2.3 |
| JMeter | 5.6.3 |
| ab | ApacheBench 2.3 |
| Dataset | 10,000 books, 1,000 members, 5,000 loans, 1,000 reservations |
| Port | 7070 |

The load generator and the server ran on the same machine. The JVM flags were confirmed with `jps -lv`.

## 3. Dataset

`./gradlew seedBench` created `database-bench.db` with the row counts above; 1,000 of the loans are overdue. The application used it through `DB_URL=jdbc:sqlite:database-bench.db`. The database was not reseeded between the baseline and the after run. The data is synthetic.

## 4. Method

- The server was started with the `installDist` start script.
- Concurrency levels: 1, 10, 50 and 100, with a new server process per level.
- Per level: one `ab` warm-up (`-n 500 -c 10`) and one JMeter warm-up, both discarded, then three JMeter runs and three `ab` runs.
- JMeter: command line mode, plan `docs/bench/library.jmx`, 60 s duration, infinite loop, ramp-up 0 s. Each thread requests `GET /books`, `GET /books/{id}`, `GET /members` and `GET /loans/overdue` in turn.
- `ab`: `ab -k -n 2000 -c N -H "Accept-Encoding: gzip" http://localhost:7070/books`.
- Both tools sent `Accept-Encoding: gzip`.
- JMeter figures come from the `GET /books` samples only. Percentiles and throughput were computed from the JTL files.
- Values are the median of three runs, with minimum and maximum in parentheses.
- A run with errors is invalid.

**Deviations**

- At concurrency 100, JMeter used a 2 s ramp-up, in both the baseline and the after run. With a 0 s ramp-up, the first connections were refused (`Connection refused`: 47, 22 and 44 errors in the three runs). Those runs were discarded.
- Baseline levels 10 and 100 were repeated: level 10 had no JMeter result files, and level 100 had the errors above.

## 5. Baseline results

Javalin 7.2.3 already compresses by default. The `GET /books` body was 1,116,789 bytes without compression and 82,888 bytes with gzip.

**JMeter, `GET /books`**

| c | Requests/s | Mean (ms) | p50 (ms) | p95 (ms) | p99 (ms) | Bytes | Errors |
|---|---|---|---|---|---|---|---|
| 1 | 8.78 (8.63-8.78) | 23 (23-24) | 23 (23-24) | 25 (25-26) | 31 (29-35) | 83,057 | 0 % |
| 10 | 1.86 (1.86-1.87) | 918 (888-970) | 907 (840-938) | 1237 (1188-1269) | 1583 (1404-1612) | 83,057 | 0 % |
| 50 | 2.02 (2.00-2.24) | 3705 (3679-3765) | 3811 (3804-3851) | 4424 (4381-4598) | 4730 (4632-5248) | 83,057 | 0 % |
| 100 | 1.77 (1.74-1.78) | 8460 (8385-8544) | 8607 (8590-8670) | 11366 (11183-11400) | 12179 (12080-12206) | 83,057 | 0 % |

**ab, `GET /books`**

| c | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) | Body bytes | Failed |
|---|---|---|---|---|---|---|
| 1 | 43.12 (43.07-43.31) | 23 (23-23) | 32 (32-32) | 34 (34-36) | 82,888 | 0 |
| 10 | 14.10 (14.09-14.68) | 708 (695-709) | 753 (752-763) | 780 (767-846) | 82,888 | 0 |
| 50 | 13.39 (13.35-13.41) | 3727 (3722-3733) | 3996 (3977-4004) | 4105 (4068-4111) | 82,888 | 0 |
| 100 | 12.28 (12.23-12.32) | 8123 (8097-8157) | 8778 (8741-8802) | 9037 (9010-9051) | 82,888 | 0 |

## 6. Technique and configuration

**Selection: pagination.** In the baseline, the p95 of `GET /books` grew from 25 ms at concurrency 1 to 4424 ms at concurrency 50, and `ab` stayed near 13 requests per second from concurrency 10 upwards. Every request read, serialized and compressed all 10,000 books. Response compression was not a candidate: Javalin already compresses, so Error #21 does not exist in this code. An in-process cache would remove the query, but the serialization and compression of 10,000 books would remain on every request. Pagination reduces the work in all of these steps. The expected effect was a p95 reduction well above 20 % and about 99 % fewer response bytes.

**Configuration**

| Item | Value |
|---|---|
| Path | `GET /books?page=1&size=20` |
| Defaults | `page=1`, `size=20` |
| Maximum size | 100 |
| Response | `{items, page, size, total}`, ordered by `id` |
| Bad input | HTTP 400 |
| Unchanged | `GET /books/{id}` |

Layers changed: `Page` (new record), `BookDao` (`listPage`, `count`), `BookService` (`listPage`), `BookController` and `app.js` (shows the first 100 books and the total). No dependency was added. `BookPaginationTest` covers the page size, order, total, last page and invalid inputs.

The after runs call `GET /books` without parameters, so they measure the default page of 20 books. The JMeter plan did not change.

## 7. After results

**JMeter, `GET /books`**

| c | Requests/s | Mean (ms) | p50 (ms) | p95 (ms) | p99 (ms) | Bytes | Errors |
|---|---|---|---|---|---|---|---|
| 1 | 10.97 (10.89-10.99) | 1 (1-1) | 1 (1-1) | 1 (1-2) | 2 (2-2) | 463 | 0 % |
| 10 | 2.10 (2.06-2.11) | 9 (8-9) | 6 (6-6) | 43 (41-44) | 43 (41-44) | 463 | 0 % |
| 50 | 2.71 (2.71-2.74) | 44 (43-46) | 26 (26-29) | 88 (83-90) | 88 (83-90) | 463 | 0 % |
| 100 | 3.37 (3.36-3.38) | 38 (38-40) | 40 (39-43) | 64 (63-69) | 75 (72-84) | 463 | 0 % |

**ab, `GET /books`**

| c | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) | Body bytes | Failed |
|---|---|---|---|---|---|---|
| 1 | 2867 (2710-3046) | 0 (0-0) | 1 (1-1) | 2 (1-2) | 330 | 0 |
| 10 | 3096 (3082-3211) | 3 (3-3) | 8 (5-9) | 11 (6-12) | 330 | 0 |
| 50 | 3209 (2903-3328) | 15 (15-17) | 25 (25-27) | 30 (30-36) | 330 | 0 |
| 100 | 2990 (2617-3111) | 32 (31-38) | 48 (46-54) | 56 (53-63) | 330 | 0 |

## 8. Comparison

**JMeter, `GET /books`**

| Concurrency | Baseline RPS | After RPS | Baseline p95 (ms) | After p95 (ms) | Baseline bytes | After bytes |
|---|---|---|---|---|---|---|
| 1 | 8.78 | 10.97 | 25 | 1 | 83,057 | 463 |
| 10 | 1.86 | 2.10 | 1237 | 43 | 83,057 | 463 |
| 50 | 2.02 | 2.71 | 4424 | 88 | 83,057 | 463 |
| 100 | 1.77 | 3.37 | 11366 | 64 | 83,057 | 463 |

![Throughput against concurrency](bench/chart-throughput.png)

![p95 latency against concurrency](bench/chart-p95.png)

**Primary metric.** The p95 at concurrency 50 went from 4424 ms to 88 ms, a **98.0 % reduction**. The difference (4336 ms) is far larger than the spread of the three runs (217 ms baseline, 7 ms after).

**Secondary.** The bytes per response, as counted by JMeter, fell by 99.4 %. The JMeter throughput of `GET /books` at concurrency 50 rose by 34 %.

**Why the JMeter throughput stays low.** Each thread runs the four requests in sequence. `GET /loans/overdue` was not changed and is now the slowest step:

| p95 at c=50 (ms) | Baseline | After |
|---|---|---|
| `GET /books/{id}` | 4 | 11 |
| `GET /members` | 657 | 661 |
| `GET /loans/overdue` | 25953 | 26988 |

The threads spend most of the time waiting for it, which limits how often they request `GET /books`. `ab` requests only `GET /books` and does not have this limit.

**Check with Little's Law** (`ab`, c=50, which has a single request type): 13.39 requests/s × 3.727 s = 49.9 in the baseline, and 3209 × 0.015 s = 48 after. Both are close to 50. The law cannot be applied to the `GET /books` row of JMeter alone to recover 50, because the threads also spend time in the other three requests.

## 9. Threats to validity

- The load generator and the server share the CPU and memory. The relative change matters more than the absolute numbers.
- The two runs return different amounts of data by design: 10,000 books before, 20 after. The browser now requests 100, which was not measured.
- **`ab` connection reuse differs.** With `-k`, the baseline reports 0 keep-alive requests (chunked responses) and the after run reports 2000 (responses with `Content-Length`). Part of the `ab` improvement comes from reusing connections. `ab` is only a sanity check; the primary metric comes from JMeter.
- Few JMeter samples per run for `GET /books` (110 to 200 at concurrency 10 and above). p95 and p99 depend on a few requests, often the first ones.
- JMeter runs at higher concurrency last longer than 60 s, because the threads finish the requests in flight.
- The baseline levels were measured at different times of the same day (12:30 to 17:40), the after run between 19:05 and 19:35.
- Concurrency 100 uses a 2 s ramp-up (section 4).
- Repeated reads of the SQLite file are probably served from the operating system cache.
- The project path was too long for the Windows start script, so it was run from a `subst` drive.

## 10. Conclusion

Pagination met the target: the p95 latency of `GET /books` at concurrency 50 fell by 98 %, and each response became much smaller. The existing behavior of `GET /books/{id}` is unchanged in its contract.

| Error | Status |
|---|---|
| #19 No performance baseline | Closed |
| #20 Unbounded result set (`GET /books`) | Closed |
| #21 No response compression | Open in the catalog; not present here, because Javalin already compresses |
| #22 No read cache | Open |

The next bottleneck is `GET /loans/overdue`, followed by `GET /members`. Both still return unpaginated lists.

## Appendix: raw evidence

- `docs/bench/library.jmx` and `docs/bench/book-ids.csv`: the JMeter plan and its data.
- `docs/bench/baseline/` and `docs/bench/after/`: JTL files, JMeter dashboards, `ab` output, `jps.txt` and response headers.
- `docs/bench/baseline/environment.txt`: environment data.
