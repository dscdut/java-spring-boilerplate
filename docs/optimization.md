# Java 25 LTS performance report

Measured on 18 December 2026 with Spring Boot 4.2.0, Temurin 25.0.5.1,
PostgreSQL 16.16 and Docker on Linux x86-64 (Ryzen 7 8840HS).

## Peak RSS and mixed-load login latency

The [Compose example](../.env.example) now sets
`APP_JVM_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=3.0 -Xms192m"`.
Compose passes this to the backend as `JDK_JAVA_OPTIONS`. The smaller G1
initial heap reduces committed memory. The higher JIT threshold defers
compilation of less frequently executed methods. The JVM still chooses
the maximum heap. Existing deployments keep their own configuration.

**Results.** Against the previous 256 MiB, 2× profile, peak RSS fell in all
six pairs. Login p95 and p99 fell in four pairs. The worst per-run p99 fell
by 10.1 ms and the range narrowed from 27.1 to 12.9 ms. The second batch
alone regressed on p99 (88.0 → 96.9 ms). These runs show a smaller spread
on this host, with no guarantee of lower latency under sustained load.

| Metric | 256 MiB, 2× | 192 MiB, 3× | Change |
| --- | ---: | ---: | ---: |
| Peak JVM RSS (MiB) | 507.94 | 463.71 | −8.7% |
| Highest peak RSS across runs (MiB) | 512.44 | 488.61 | −4.7% |
| Login p95 (ms) | 86.69 | 78.72 | −9.2% |
| Login p99 (ms) | 96.42 | 90.81 | −5.8% |
| Highest login p99 across runs (ms) | 110.64 | 100.52 | −9.2% |
| Login requests/s | 42.50 | 42.80 | +0.7% |
| JVM CPU (% of host) | 22.79 | 22.11 | −0.68 percentage points |
| Peak heap used at GC (MiB) | 192.88 | 153.09 | −20.6% |
| GC pause count | 26 | 14 | −46.2% |
| Total GC pause time (ms) | 108.95 | 66.83 | −38.7% |
| Longest GC pause (ms) | 10.45 | 12.23 | +16.9% |

Values are medians of six fresh JVMs per profile unless labeled otherwise.
RSS comes from `VmHWM`. JFR covers startup, warm-up and timed traffic.
During the measured login window alone, the median longest pause was
6.12 → 5.95 ms. One of six baseline p99 observations overlapped a GC
pause, compared with zero of six on the new profile.

| Route | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) |
| --- | ---: | ---: | ---: | ---: |
| Login | 42.50 → 42.80 | 64.50 → 64.19 | 86.69 → 78.72 | 96.42 → 90.81 |
| Register | 8.50 → 8.55 | 90.35 → 88.65 | 130.40 → 130.75 | 149.35 → 152.90 |
| List users | 85.00 → 85.60 | 3.60 → 3.90 | 7.10 → 6.75 | 9.40 → 8.60 |

### Repeatability

The [mixed workload](performance.md#peak-rss-and-login-percentiles) used
four clients, 320 warm-up requests and 3,200 measured requests per JVM.
The second batch reversed the order of each pair. Each arrow compares the
previous profile (`75f21b1b112e`) with the new one (`b76e99f26234`).
Both images shared the application, JRE, Leyden cache and BCrypt cost.

| Pair | Peak RSS (MiB) | Login p95 (ms) | Login p99 (ms) | CPU outside JVM (%) |
| --- | ---: | ---: | ---: | ---: |
| A1 | 508.4 → 463.6 | 87.6 → 75.5 | 97.2 → 89.5 | 21.3 → 14.3 |
| A2 | 508.2 → 470.7 | 88.3 → 83.9 | 95.7 → 92.1 | 23.8 → 20.1 |
| A3 | 498.2 → 463.2 | 86.7 → 79.4 | 103.0 → 87.6 | 24.0 → 19.4 |
| B1 | 507.4 → 488.6 | 70.5 → 78.1 | 83.5 → 96.9 | 9.8 → 15.8 |
| B2 | 512.4 → 463.8 | 86.7 → 77.9 | 110.6 → 89.2 | 17.9 → 13.6 |
| B3 | 507.6 → 463.2 | 73.0 → 85.7 | 88.0 → 100.5 | 12.6 → 17.7 |

Login latency moved in the same direction as CPU outside the JVM in every
pair. This estimate uses mean JFR machine load minus JVM load between the
first and last measured logins. Recorded compilation time in that window
fell from 1.47 to 0.61 s (sum of event durations, which can overlap).
The trial cannot isolate the effects of heap size, JIT and host activity.
Pooling all 6,000 logins per profile gives p95 of 85.10 → 80.12 ms and
p99 of 95.77 → 93.84 ms. The tables use per-run nearest ranks instead.

**Rejected alternative.** With the original 2× threshold, a 160 MiB heap
cut RSS from 507.7 to 447.2 MiB across three pairs but increased p95
from 77.3 to 79.8 ms. Login p99 was 88.5 → 88.3 ms and total pause time
was 95.98 → 101.85 ms. Both experiments completed 57,600 measured
requests in total without HTTP errors or HikariCP timeouts.

All 67 Java tests passed with the 192 MiB, 3× profile on Java 25.
Both benchmark tests passed. Compose resolved the example, an empty
value and an explicit override as expected.

## GC pauses and concurrent login latency

The previous Compose example kept G1 and added `-Xms256m` to
`APP_JVM_OPTIONS`. Under concurrent traffic, median total GC pause time
fell **22.7%** (87.12 → 67.32 ms) and the longest pause fell **19.7%**
(10.26 → 8.24 ms). Login p99 fell **6.3%** (85.8 → 80.4 ms). Login p95
rose from 66.3 to 68.6 ms and throughput fell from 48.8 to 48.5 logins/s.

**Memory cost.** The baseline's committed heap shrank to 114–120 MiB at
GC. The new minimum held it at 256 MiB or more. Peak process RSS rose
18.2% (427.8 → 505.6 MiB).
Reserve memory for the JVM outside the heap as well.

**Uncertainty.** The three paired p99 results were 71.9 → 75.9,
86.4 → 80.4 and 85.8 → 88.9 ms. Only one pair improved. The lower median
is a local observation, with insufficient evidence of a repeatable p99 gain.
Shenandoah cut GC pauses more sharply but increased concurrent login p99
and memory use in both trials.

The baseline is the previous JIT profile with G1 (`boilerplate:login2`,
image `5683ecebb855`). Each row compares that baseline with one candidate
tested in the same session. The application, JRE, AOT cache, four compiler
threads, 2× compilation threshold and BCrypt cost are identical. The heap
limit for [Generational Shenandoah](https://inside.java/2025/10/20/jdk-25-performance-improvements/)
is a maximum. G1's minimum sets its initial heap and leaves the maximum
under JVM control.

### Latency and resources

| Workload | Candidate | Total pause (ms) | Longest (ms) | Pauses | Peak RSS (MiB) | JVM CPU (%) | JFR (s) |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Concurrent | Shenandoah, 256 MiB | 102.99 → 5.26 | 10.00 → 0.19 | 52 → 103 | 421.0 → 579.7 | 23.35 → 24.33 | 30 → 32 |
| Concurrent | Shenandoah, 256 MiB, 1 worker | 61.60 → 5.07 | 10.87 → 0.26 | 19 → 94 | 423.5 → 574.4 | 23.08 → 23.74 | 27 → 29 |
| Concurrent | G1, 256 MiB minimum | 87.12 → 67.32 | 10.26 → 8.24 | 47 → 22 | 427.8 → 505.6 | 23.41 → 23.19 | 26 → 27 |
| Phased | Shenandoah, default heap | 79.47 → 1.20 | 12.00 → 0.30 | 19 → 12 | 427.5 → 1,491.8 | 20.37 → 21.53 | 21 → 22 |
| Phased | Shenandoah, 256 MiB | 63.90 → 2.64 | 9.39 → 0.18 | 19 → 50 | 432.3 → 597.8 | 20.46 → 22.06 | 20 → 21 |

Each arrow shows the median of three runs per configuration, alternating
order. Pause metrics include startup, warm-up and measured requests.
JFR counts top-level `jdk.GCPhasePause` events. Concurrent GC work can
consume CPU outside these pauses. RSS covers the whole JVM process.

<details>
<summary>HTTP throughput and latency by route</summary>

| Workload | Candidate | Route | Requests/s | p50 (ms) | p95 (ms) | p99 (ms) |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| Concurrent | Shenandoah, 256 MiB | login | 42.3 → 39.9 | 66.5 → 70.6 | 79.5 → 90.5 | 89.3 → 101.6 |
| Concurrent | Shenandoah, 256 MiB | register | 8.5 → 8.0 | 86.1 → 92.8 | 122.2 → 130.4 | 157.6 → 143.6 |
| Concurrent | Shenandoah, 256 MiB | users | 84.6 → 79.7 | 3.7 → 3.7 | 6.0 → 6.9 | 7.9 → 8.7 |
| Concurrent | Shenandoah, 256 MiB, 1 worker | login | 48.5 → 46.3 | 58.9 → 62.5 | 66.1 → 72.8 | 84.2 → 89.1 |
| Concurrent | Shenandoah, 256 MiB, 1 worker | register | 9.7 → 9.3 | 78.6 → 77.2 | 106.8 → 109.9 | 144.1 → 123.0 |
| Concurrent | Shenandoah, 256 MiB, 1 worker | users | 97.1 → 92.6 | 2.8 → 2.9 | 5.1 → 5.1 | 6.8 → 7.0 |
| Concurrent | G1, 256 MiB minimum | login | 48.8 → 48.5 | 59.0 → 59.9 | 66.3 → 68.6 | 85.8 → 80.4 |
| Concurrent | G1, 256 MiB minimum | register | 9.8 → 9.7 | 75.1 → 75.2 | 102.5 → 99.7 | 107.8 → 112.9 |
| Concurrent | G1, 256 MiB minimum | users | 97.6 → 96.9 | 2.8 → 2.9 | 4.9 → 5.1 | 6.3 → 6.6 |
| Phased | Shenandoah, default heap | login | 57.7 → 59.5 | 68.0 → 66.4 | 76.7 → 74.9 | 80.4 → 77.0 |
| Phased | Shenandoah, default heap | register | 43.0 → 39.4 | 89.3 → 99.7 | 121.4 → 143.7 | 150.5 → 169.6 |
| Phased | Shenandoah, default heap | users | 787.9 → 814.1 | 4.9 → 4.8 | 6.7 → 5.9 | 8.9 → 6.7 |
| Phased | Shenandoah, 256 MiB | login | 59.1 → 62.7 | 66.9 → 63.3 | 78.6 → 70.1 | 89.7 → 79.4 |
| Phased | Shenandoah, 256 MiB | register | 39.9 → 38.4 | 91.0 → 99.2 | 151.5 → 144.1 | 156.8 → 165.9 |
| Phased | Shenandoah, 256 MiB | users | 977.7 → 824.5 | 4.0 → 4.7 | 5.0 → 6.0 | 6.1 → 6.8 |

</details>

**Concurrent mode** uses four clients and interleaves 200 registrations, 1,000
logins and 2,000 list requests after 320 warm-up requests. Rates use the
same elapsed time across routes. **Phased** runs each endpoint separately
using the earlier `--warm` method. Compare within a row because background
load varied on this shared machine.

**Do pauses explain p99?** In the G1 heap trial, none of the six requests
at the p99 rank overlapped a recorded pause. Of the ten slowest requests
per run, four of 30 baseline logins overlapped a pause (at most 2.61 ms)
and zero of 30 did with the new minimum. The data cannot attribute the
change in p99 directly to shorter pauses.

The five GC comparisons completed 86,400 measured requests without HTTP
errors or HikariCP timeouts. The four clients ran on the Docker host.
The concurrent mix uses a fixed seed and a 1:5:10 request ratio.
All 67 Java tests passed on Java 25 with the JIT profile and `-Xms256m`.
Both benchmark tests passed.

See [the benchmark instructions](performance.md#gc-pauses-and-concurrent-requests)
for the image definitions, request mix and [JFR analysis](../scripts/GcOverlap.java).

<details>
<summary>Earlier JIT, persistence and startup measurements</summary>

## Earlier JIT tuning and login measurements

The earlier Compose sample used
`APP_JVM_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=2.0"`.
With login traffic alone, p99 fell 8.5%, CPU time per login fell 2.5%
and throughput rose 2.2%. The phased workload showed a 2.6% relative drop in mean CPU usage and essentially
unchanged login p99 (+0.1 ms). Phased login throughput fell 1.2%.

The 5× trial reduced phased login p99 by 8.6% and JVM CPU use by 16.5%
relative to its baseline. Registration and list throughput each fell
13.9%. The JIT profile uses 2× to limit the impact on other routes. With 2×,
registration throughput rose 3.4% and list throughput rose 3.7%.

In the isolated 2× trial, GC ran more often (8 → 36 collections). Total pause
time rose from 49.60 to 83.37 ms while the longest pause fell from 13.12
to 11.21 ms. The phased trial showed a lower pause total. For long-lived
processes, measure steady-state throughput under the expected load
before applying the example settings.

The baseline uses the revised Alpine image with four compiler threads
(`7663078b70bc`). Each trial changes only
[`-XX:CompileThresholdScaling`](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#advanced-jit-compiler-options-for-java).
A multiplier above 1 delays JIT compilation. The application, JRE, Leyden
cache and BCrypt work factor are identical. Each arrow compares the default
threshold with the stated multiplier in the same trial. Host load and
warm-up periods varied across experiments. Compare within each row. The
earlier 74.3 ms p99 came from a separate run.

| Workload and multiplier | Logins/s | p50 (ms) | p95 (ms) | p99 (ms) |
| --- | ---: | ---: | ---: | ---: |
| Phased, 2× | 58.2 → 57.5 | 66.7 → 67.2 | 86.5 → 80.4 | 90.7 → 90.8 |
| Login only, 2× | 59.0 → 60.3 | 67.1 → 65.3 | 76.5 → 76.5 | 94.3 → 86.3 |
| Phased, 5× | 56.6 → 56.9 | 68.6 → 68.5 | 81.7 → 77.5 | 90.5 → 82.7 |

| Trial | JVM CPU (% of host) | CPU ms/login | Peak RSS (MiB) | GC pauses (ms total) | JFR duration (s) |
| --- | ---: | ---: | ---: | ---: | ---: |
| Phased, 2× | 21.67 → 21.11 | — | 482.1 → 427.8 | 76.28 → 67.55 | 22 → 20 |
| Login only, 2× | 25.19 → 23.20 | 69.16 → 67.46 | 412.0 → 391.9 | 49.60 → 83.37 | 24 → 22 |
| Phased, 5× | 21.64 → 18.06 | — | 438.9 → 409.9 | 75.50 → 70.69 | 20 → 23 |

**Diagnosis.** BCrypt was the top frame in 94.6% of Java execution
samples in the isolated baseline and 94.1% at 2×. The median
sum of recorded JIT compilation durations fell from 5.77 s to 2.29 s.
These durations can overlap and do not measure CPU time directly.
Reducing the compiler count to two or suppressing application logs gave
inconsistent p99 results. The application still performs the same
authentication, logging and password checks.

**Protocol.** Each trial alternated two images across three pairs of fresh
JVMs with four concurrent clients. Values are medians of the per-run
metrics. The phased workload measures 200 logins after 100 warm-up logins,
between registration and listing. The isolated workload measures 1,000
logins after 100 warm-up logins. It checks for a token on every response.
CPU ms/login uses the change in Micrometer's `process.cpu.time` during the
measured logins. JFR reports mean JVM CPU usage across the full process
lifetime, including startup. The three trials completed 34,800 measured
requests without HTTP errors. [Run the comparison](performance.md#login-latency-and-cpu-cost).

## Earlier measurements

| Build | Identifier | Configuration |
| --- | --- | --- |
| Original | `3e1eebd` | Executable JAR, virtual threads |
| Previous | `ce35f166b800` | P0–P3, compact object headers, Leyden cache, Ubuntu JRE |
| Revised | `e95866647b13` | Same JVM features, fewer database operations, Alpine JRE |

Each comparison used a fresh baseline. The original identifier is a Git
commit. The others are local image IDs. Compare within each row because
the host also ran other workloads.

### Findings and changes

| Path | Evidence | Change |
| --- | --- | --- |
| Registration | An email existence check borrowed a connection before hashing. The write transaction acquired another. | [RegistrationService](../src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/RegistrationService.java) hashes outside the transaction. PostgreSQL enforces `uk_users_email` on insert. [UserWriter](../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/persistence/UserWriter.java) translates duplicate key errors into the application exception for HTTP 409. Duplicate attempts now incur the full BCrypt cost. |
| Login | A join fetched 13 columns and materialized two entities. | [UserRepository](../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/persistence/UserRepository.java) projects the account ID, password hash and role name into `LoginCredentials` in one SELECT. |
| Authorization and listing | Each list request opened two read-only transactions. | Single-statement credential and role lookups run in autocommit mode. The page and count queries retain their shared read-only transaction. Every authenticated list request still verifies its JWT and reads the current role. |
| Packaging | The previous image contained a 132.4 MiB AOT cache. | The [Dockerfile](../Dockerfile) trains and verifies the cache on Temurin 25 Alpine. The revised image is 150.9 MiB smaller. Check native agents and JNI libraries for musl compatibility. |

A separate PostgreSQL probe used `pg_stat_statements` with a warm-up request
before each endpoint. Registration dropped from three application statements
to two. Ten logins issued ten SELECTs in each build. Explicit read-only
transactions fell from ten to zero. For 100 list requests the count fell
from 200 to 100. Both builds issued 300 SELECTs, including authorization.
Their combined server execution time was 14.37 ms and 11.68 ms respectively.
These totals exclude network and JVM time and cannot explain individual p99 spikes.

### HTTP measurements

Throughput is in requests per second and latency in milliseconds.

| Endpoint | Build | Requests/s | p50 | p95 | p99 |
| --- | --- | ---: | ---: | ---: | ---: |
| POST /auth/register | Original → previous | 42.5 → 36.0 | 91.5 → 107.6 | 112.2 → 138.0 | 122.0 → 160.1 |
| POST /auth/register | Previous → revised | 39.5 → 35.9 | 94.9 → 107.7 | 127.3 → 158.3 | 135.3 → 162.8 |
| POST /auth/login | Original → previous | 59.9 → 55.5 | 65.6 → 67.8 | 74.8 → 78.2 | 83.8 → 80.2 |
| POST /auth/login | Previous → revised | 59.0 → 56.2 | 67.7 → 69.2 | 73.4 → 81.3 | 76.1 → 81.9 |
| GET /users | Original → previous | 413.0 → 424.3 | 9.4 → 8.5 | 11.5 → 15.7 | 12.5 → 21.2 |
| GET /users | Previous → revised | 438.2 → 417.2 | 8.4 → 9.7 | 15.0 → 11.1 | 18.8 → 11.9 |

In these short runs p99 is the second slowest of 100 observations.
The longer comparisons below use 200 measured requests per auth endpoint
and 2,000 list requests per run.

#### Previous → revised with default JVM settings

| Endpoint | Requests/s | p50 | p95 | p99 |
| --- | ---: | ---: | ---: | ---: |
| POST /auth/register | 47.0 → 40.2 | 83.8 → 94.1 | 103.5 → 136.4 | 109.4 → 150.1 |
| POST /auth/login | 60.1 → 61.4 | 65.5 → 63.4 | 82.8 → 86.8 | 87.2 → 95.1 |
| GET /users | 896.4 → 896.8 | 4.1 → 4.2 | 6.2 → 6.1 | 7.1 → 6.7 |

Login throughput rose 2.2% and registration throughput fell 14.5%.
Peak RSS fell from 451.1 to 438.1 MiB and connection acquisitions fell
from 6,903 to 6,603. JVM CPU usage rose from 20.98% to 22.19%. JFR
recorded six pinning events per run before the change and zero after it.

#### Revised image with 12 → 4 JIT compiler threads

The [compiler thread trial](performance.md#jit-compiler-threads) used the
short workload. HotSpot selected 12 threads on 16 logical CPUs by default.
With four threads, peak RSS fell from 413.8 to 404.5 MiB.

| Endpoint | Requests/s | p50 | p95 | p99 |
| --- | ---: | ---: | ---: | ---: |
| POST /auth/register | 40.3 → 44.9 | 98.2 → 87.3 | 129.8 → 107.3 | 165.0 → 111.8 |
| POST /auth/login | 61.4 → 60.8 | 64.0 → 65.7 | 72.5 → 71.9 | 76.3 → 73.6 |
| GET /users | 515.3 → 513.1 | 7.7 → 7.7 | 9.7 → 9.0 | 10.4 → 9.5 |

#### Previous → revised with four compiler threads and longer warm-up

| Endpoint | Requests/s | p50 | p95 | p99 |
| --- | ---: | ---: | ---: | ---: |
| POST /auth/register | 41.3 → 45.7 | 89.5 → 85.4 | 138.0 → 113.9 | 147.6 → 141.2 |
| POST /auth/login | 66.7 → 66.4 | 59.6 → 59.7 | 63.9 → 68.1 | 66.7 → 74.3 |
| GET /users | 1024.7 → 1060.1 | 3.8 → 3.7 | 5.2 → 4.6 | 6.0 → 5.9 |

Registration throughput improved 10.7% and list throughput improved 3.5%.
Login p99 increased 11.4%, prompting the threshold trials above.

### Startup, memory and database connections

| Metric | Original → previous | Previous → revised | Previous → revised, 4 JIT threads (longer warm-up) |
| --- | ---: | ---: | ---: |
| Application ready time (s) | 6.831 → 2.838 | 2.728 → 2.799 | N/A |
| Docker image size (MiB) | 580.4 → 741.7 | 741.7 → 590.9 | 741.7 → 590.9 |
| AOT cache (MiB) | 0 → 132.4 | 132.4 → 132.3 | 132.4 → 132.3 |
| JFR duration (s) | 13 → 10 | 9 → 10 | 19 → 19 |
| JVM CPU usage (% of host) | 16.13 → 18.76 | 20.36 → 20.27 | 19.73 → 21.15 |
| BCrypt share of Java samples (%) | 81.04 → 85.73 | 84.06 → 84.04 | 83.81 → 84.30 |
| Peak RSS (MiB) | 410.2 → 435.6 | 432.1 → 413.2 | 463.7 → 430.3 |
| Largest heap observed at GC (MiB) | 87.3 → 115.8 | 116.4 → 116.7 | 117.5 → 115.0 |
| GC cycles / pauses | 26 / 31 → 15 / 17 | 15 / 17 → 14 / 16 | 33 / 35 → 18 / 20 |
| Total GC pause time (ms) | 136.15 → 63.84 | 68.15 → 74.39 | 81.14 → 65.29 |
| Longest GC pause (ms) | 11.04 → 11.17 | 12.37 → 14.83 | 12.10 → 10.05 |
| Virtual thread pinning events by run | 3, 0, 3 → 3, 6, 15 | 0, 6, 0 → 0, 0, 0 | 3, 6, 0 → 6, 0, 0 |
| HikariCP acquisitions | 443 → 553 | 553 → 443 | 6,903 → 6,603 |
| Mean acquisition time (µs) | 41.00 → 35.19 | 32.39 → 42.91 | 9.82 → 8.13 |
| Maximum acquisition time (ms) | 8.08 → 4.64 | 3.64 → 4.61 | 4.15 → 3.88 |
| Total acquisition time (ms) | 18.16 → 19.46 | 17.91 → 19.01 | 67.77 → 53.69 |
| Active / pending at exit / timeouts | 0 / 0 / 0 → 0 / 0 / 0 | 0 / 0 / 0 → 0 / 0 / 0 | 0 / 0 / 0 → 0 / 0 / 0 |

Startup uses three fresh JVMs without profiling, after migrations. The first
two comparisons use short profiles. The final comparison uses the longer
warm-up and skips startup timing. All profiles include JVM startup.
GC totals span different recording lengths. JFR recorded class loading during earlier pinning events. Zero events in a run cannot rule out
pinning under other loads. HikariCP snapshots can miss transient queues.

### Isolated checks

- **Leyden.** On the previous build, switching from default CDS to the AOT
  cache reduced median startup from 5.878 s to 3.209 s (45.4%). Both runs
  used the same extracted JAR and compact headers. The Docker build uses
  `-XX:AOTCacheOutput` through Spring context refresh, verifies the cache
  with `-XX:AOTMode=on --dry-run` and starts with `-XX:AOTCache=app.aot`.
- **Lilliput.** [Gradle](../build.gradle.kts) and Docker enable
  `-XX:+UseCompactObjectHeaders`. On Temurin 25.0.5, switching the flag on
  reduced shallow size from 32 to 24 bytes for `UserInfoResponse` and
  from 24 to 16 bytes for `RoleDto`. `AccountView` stayed at 32 bytes.
  `Instrumentation.getObjectSize` excludes referenced objects.
- **Loom.** Virtual threads were already enabled. The previous build added
  [keep-alive](../src/main/resources/application.yaml) and reused the JWT
  verifier. All builds read the current role on authenticated requests.
  The build uses stable Java 25 features only.
- **Persistence.** With one administrator and two members, the original
  list request issued five SELECTs. The DTO projection reduced this to
  three, including the role check and count. The original registration held
  one connection during BCrypt. Both optimized builds held zero.

</details>

## Verification and limits

[Reproduce the phased workloads](performance.md#compare-two-revisions) with
the [benchmark driver](../scripts/benchmark.py). The earlier four trials
completed 32,400 measured requests without HTTP errors. The original build
passed 49 of 49 tests. Both later builds passed 67 of 67. All 67 tests also passed with the
2× threshold and four compiler threads on Java 25. The
[database test](../src/test/java/com/gdsc/boilerplate/springboot/integration/AccountPersistenceIT.java)
checks connection acquisitions and entity loads.

The host was shared. Short local trials cannot predict sustained production
throughput. Recheck latency and CPU under the deployment's CPU quota and
request mix before adopting JVM flags.
