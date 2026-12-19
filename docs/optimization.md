# Java 25 LTS Performance Report

> **Summary:** This report documents the benchmark evidence behind the current [Compose example](../.env.example):
> `APP_JVM_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=3.0 -Xms192m"`
> - **Why this profile won:** Compared with the previous `256 MiB, 2×` profile, it cut **Peak JVM RSS by 8.7%** (to `463.71 MiB`), reduced **GC pause count by 46.2%**, and narrowed run-to-run $p99$ latency variance.
> - **Test environment:** Measured on `18 December 2026` with Spring Boot `4.2.0`, Temurin `25.0.5.1`, PostgreSQL `16.16`, and Docker on Linux x86-64 (Ryzen 7 8840HS). Reported values are **medians** across fresh JVMs unless noted otherwise.

---

## 1. Current profile: Peak RSS and mixed-load login latency (`192 MiB, 3×`)

Compose passes `APP_JVM_OPTIONS` to the backend as `JDK_JAVA_OPTIONS`. Lowering the G1 initial heap from `256 MiB` to `192 MiB` reduces committed memory. Raising the JIT threshold from `2×` to `3×` delays compilation of cold methods. HotSpot still controls the maximum heap. Existing deployments keep their own settings.

**Key findings (6 paired JVMs per profile):**
- **Memory:** Peak RSS dropped in **all 6/6 pairs** (`507.94 → 463.71 MiB`).
- **Latency:** Login $p95$ and $p99$ improved in **4/6 pairs**. The worst single-run $p99$ fell by `10.1 ms`, and the $p99$ spread narrowed from `27.1 ms` to `12.9 ms`. However, batch B alone regressed on $p99$ (`88.0 → 96.9 ms`). These runs show smaller spread on this host, with no guarantee of lower latency under sustained production load.

| Metric (median of 6 JVMs) | `256 MiB, 2×` | `192 MiB, 3×` | Change |
| --- | ---: | ---: | ---: |
| Peak JVM RSS (`VmHWM`, MiB) | `507.94` | `463.71` | **−8.7%** |
| Highest peak RSS across runs (MiB) | `512.44` | `488.61` | −4.7% |
| Login $p95$ (ms) | `86.69` | `78.72` | **−9.2%** |
| Login $p99$ (ms) | `96.42` | `90.81` | **−5.8%** |
| Highest login $p99$ across runs (ms) | `110.64` | `100.52` | −9.2% |
| Login throughput (`requests/s`) | `42.50` | `42.80` | +0.7% |
| JVM CPU (% of host) | `22.79` | `22.11` | −0.68 percentage points |
| Peak heap used at GC (MiB) | `192.88` | `153.09` | −20.6% |
| GC pause count | `26` | `14` | **−46.2%** |
| Total GC pause time (ms) | `108.95` | `66.83` | **−38.7%** |
| Longest GC pause (ms) | `10.45` | `12.23` | +16.9% |

*JFR scope:* Traces cover startup, warm-up, and measured traffic. During the measured login window alone, median longest GC pause was `6.12 → 5.95 ms`. One of six baseline $p99$ observations overlapped a GC pause, compared with zero of six on the new profile.

| Route | `Requests/s` | $p50$ (ms) | $p95$ (ms) | $p99$ (ms) |
| --- | ---: | ---: | ---: | ---: |
| Login | `42.50 → 42.80` | `64.50 → 64.19` | `86.69 → 78.72` | `96.42 → 90.81` |
| Register | `8.50 → 8.55` | `90.35 → 88.65` | `130.40 → 130.75` | `149.35 → 152.90` |
| List users | `85.00 → 85.60` | `3.60 → 3.90` | `7.10 → 6.75` | `9.40 → 8.60` |

### Repeatability and host CPU noise

The [mixed-load benchmark](benchmark.md#peak-rss-and-login-percentiles) ran 4 clients with `320` warm-up requests and `3,200` measured requests per JVM. Batch B reversed the execution order inside each pair compared with batch A. Both images (`75f21b1b112e` vs. `b76e99f26234`) shared the application, JRE, Leyden cache, and BCrypt cost.

| Pair | Peak RSS (MiB) | Login $p95$ (ms) | Login $p99$ (ms) | CPU outside JVM (%) |
| --- | ---: | ---: | ---: | ---: |
| A1 | `508.4 → 463.6` | `87.6 → 75.5` | `97.2 → 89.5` | `21.3 → 14.3` |
| A2 | `508.2 → 470.7` | `88.3 → 83.9` | `95.7 → 92.1` | `23.8 → 20.1` |
| A3 | `498.2 → 463.2` | `86.7 → 79.4` | `103.0 → 87.6` | `24.0 → 19.4` |
| B1 | `507.4 → 488.6` | `70.5 → 78.1` | `83.5 → 96.9` | `9.8 → 15.8` |
| B2 | `512.4 → 463.8` | `86.7 → 77.9` | `110.6 → 89.2` | `17.9 → 13.6` |
| B3 | `507.6 → 463.2` | `73.0 → 85.7` | `88.0 → 100.5` | `12.6 → 17.7` |

- **Host noise correlation:** Login latency moved in the same direction as **CPU outside the JVM** (estimated as mean JFR machine CPU minus JVM CPU during the login window) in **every single pair**. Recorded JIT compilation durations dropped from `1.47 s` to `0.61 s` (sum of potentially overlapping events). Because heap size and JIT threshold changed together, this trial cannot isolate each flag's effect.
- Pooling all `6,000` logins per profile gives $p95$ of `85.10 → 80.12 ms` and $p99$ of `95.77 → 93.84 ms` (tables report per-run nearest ranks instead).
- **Rejected alternative (`160 MiB, 2×`):** Cutting `-Xms` to `160 MiB` across three pairs lowered RSS from `507.7` to `447.2 MiB`, but increased login $p95$ (`77.3 → 79.8 ms`), left $p99$ nearly flat (`88.5 → 88.3 ms`), and raised total GC pause time (`95.98 → 101.85 ms`).
- **Verification:** Both trials completed `57,600` measured requests with zero HTTP errors or HikariCP timeouts. All `67/67` Java tests and both benchmark tests passed. Compose resolved the default example, an empty value, and explicit overrides as expected.

### 1.1. G1 vs. Generational Shenandoah

Before settling on `192 MiB`, we tested increasing G1's initial heap (`-Xms256m`) and switching to [Generational Shenandoah](https://inside.java/2025/10/20/jdk-25-performance-improvements/) (note: `256 MiB` is a *maximum* heap limit `-Xmx256m` for Shenandoah, whereas `-Xms256m` is a *minimum* initial heap for G1).

Each row compares one candidate against the G1 baseline (`boilerplate:login2`, image `5683ecebb855`, 4 compiler threads, `2×` JIT threshold):

| Workload | Candidate | Total pause (ms) | Longest (ms) | Pauses | Peak RSS (MiB) | JVM CPU (%) | JFR (s) |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Concurrent | Shenandoah, `256 MiB` | `102.99 → 5.26` | `10.00 → 0.19` | `52 → 103` | `421.0 → 579.7` | `23.35 → 24.33` | `30 → 32` |
| Concurrent | Shenandoah, `256 MiB`, 1 worker | `61.60 → 5.07` | `10.87 → 0.26` | `19 → 94` | `423.5 → 574.4` | `23.08 → 23.74` | `27 → 29` |
| Concurrent | G1, `-Xms256m` | `87.12 → 67.32` | `10.26 → 8.24` | `47 → 22` | `427.8 → 505.6` | `23.41 → 23.19` | `26 → 27` |
| Phased | Shenandoah, default heap | `79.47 → 1.20` | `12.00 → 0.30` | `19 → 12` | `427.5 → 1,491.8` | `20.37 → 21.53` | `21 → 22` |
| Phased | Shenandoah, `256 MiB` | `63.90 → 2.64` | `9.39 → 0.18` | `19 → 50` | `432.3 → 597.8` | `20.46 → 22.06` | `20 → 21` |

*Key takeaways (median of 3 alternating runs):*
- **Why Shenandoah was rejected:** Although Shenandoah cut `jdk.GCPhasePause` pauses below `0.3 ms`, concurrent GC work increased memory use sharply (`574–1,491.8 MiB` RSS vs. `421–432 MiB`) and worsened concurrent login $p99$ in both trials.
- **Why G1 `-Xms256m` was inconclusive:** It cut median total GC pause time by **22.7%** (`87.12 → 67.32 ms`) and longest pause by **19.7%** (`10.26 → 8.24 ms`). However, keeping a `256 MiB` floor raised Peak RSS by **18.2%** (`427.8 → 505.6 MiB`, whereas baseline shrank to `114–120 MiB`). Across three pairs, only one improved login $p99$ (`71.9 → 75.9`, `86.4 → 80.4`, `85.8 → 88.9 ms`), login $p95$ rose (`66.3 → 68.6 ms`), and zero of six $p99$ requests overlapped a recorded pause ([GcOverlap.java](../scripts/GcOverlap.java)).

<details open>
<summary>HTTP throughput and latency by route (G1 vs. Shenandoah)</summary>

| Workload | Candidate | Route | `Requests/s` | $p50$ (ms) | $p95$ (ms) | $p99$ (ms) |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| Concurrent | Shenandoah, `256 MiB` | login | `42.3 → 39.9` | `66.5 → 70.6` | `79.5 → 90.5` | `89.3 → 101.6` |
| Concurrent | Shenandoah, `256 MiB` | register | `8.5 → 8.0` | `86.1 → 92.8` | `122.2 → 130.4` | `157.6 → 143.6` |
| Concurrent | Shenandoah, `256 MiB` | users | `84.6 → 79.7` | `3.7 → 3.7` | `6.0 → 6.9` | `7.9 → 8.7` |
| Concurrent | Shenandoah, `256 MiB`, 1 worker | login | `48.5 → 46.3` | `58.9 → 62.5` | `66.1 → 72.8` | `84.2 → 89.1` |
| Concurrent | Shenandoah, `256 MiB`, 1 worker | register | `9.7 → 9.3` | `78.6 → 77.2` | `106.8 → 109.9` | `144.1 → 123.0` |
| Concurrent | Shenandoah, `256 MiB`, 1 worker | users | `97.1 → 92.6` | `2.8 → 2.9` | `5.1 → 5.1` | `6.8 → 7.0` |
| Concurrent | G1, `-Xms256m` | login | `48.8 → 48.5` | `59.0 → 59.9` | `66.3 → 68.6` | `85.8 → 80.4` |
| Concurrent | G1, `-Xms256m` | register | `9.8 → 9.7` | `75.1 → 75.2` | `102.5 → 99.7` | `107.8 → 112.9` |
| Concurrent | G1, `-Xms256m` | users | `97.6 → 96.9` | `2.8 → 2.9` | `4.9 → 5.1` | `6.3 → 6.6` |
| Phased | Shenandoah, default heap | login | `57.7 → 59.5` | `68.0 → 66.4` | `76.7 → 74.9` | `80.4 → 77.0` |
| Phased | Shenandoah, default heap | register | `43.0 → 39.4` | `89.3 → 99.7` | `121.4 → 143.7` | `150.5 → 169.6` |
| Phased | Shenandoah, default heap | users | `787.9 → 814.1` | `4.9 → 4.8` | `6.7 → 5.9` | `8.9 → 6.7` |
| Phased | Shenandoah, `256 MiB` | login | `59.1 → 62.7` | `66.9 → 63.3` | `78.6 → 70.1` | `89.7 → 79.4` |
| Phased | Shenandoah, `256 MiB` | register | `39.9 → 38.4` | `91.0 → 99.2` | `151.5 → 144.1` | `156.8 → 165.9` |
| Phased | Shenandoah, `256 MiB` | users | `977.7 → 824.5` | `4.0 → 4.7` | `5.0 → 6.0` | `6.1 → 6.8` |

*Notes:* **Concurrent** interleaves 200 register, 1,000 login, and 2,000 list requests (1:5:10 ratio, seed 42) after 320 warm-up calls. **Phased** runs routes sequentially via `--warm`. In the G1 trial, 4 of 30 slowest baseline logins overlapped a pause (at most `2.61 ms`) vs. 0 of 30 with `-Xms256m`. All five GC trials completed `86,400` measured requests with zero errors and passed `67/67` Java tests and both benchmark tests. See [GC pauses](benchmark.md#gc-pauses-and-concurrent-requests---mixed).

</details>

---

## Historical optimization rounds (Reference archive)

<details>
<summary>Expand to view earlier JIT tuning, DB/Alpine optimization, and isolated feature checks</summary>

## 2. Earlier JIT tuning and login CPU measurements

These trials isolated [`-XX:CompileThresholdScaling`](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#advanced-jit-compiler-options-for-java) on the 4-compiler-thread Alpine image (`7663078b70bc`). Each row compares the default threshold against `2×` or `5×` in the same session ([reproduction steps](benchmark.md#login-latency-and-cpu-cost---login-only)):

| Workload and multiplier | `Logins/s` | $p50$ (ms) | $p95$ (ms) | $p99$ (ms) |
| --- | ---: | ---: | ---: | ---: |
| Phased, `2×` | `58.2 → 57.5` | `66.7 → 67.2` | `86.5 → 80.4` | `90.7 → 90.8` |
| Login only, `2×` | `59.0 → 60.3` | `67.1 → 65.3` | `76.5 → 76.5` | `94.3 → 86.3` |
| Phased, `5×` | `56.6 → 56.9` | `68.6 → 68.5` | `81.7 → 77.5` | `90.5 → 82.7` |

| Trial | JVM CPU (% host) | CPU ms/login | Peak RSS (MiB) | GC pauses (ms total) | JFR (s) |
| --- | ---: | ---: | ---: | ---: | ---: |
| Phased, `2×` | `21.67 → 21.11` | — | `482.1 → 427.8` | `76.28 → 67.55` | `22 → 20` |
| Login only, `2×` | `25.19 → 23.20` | `69.16 → 67.46` | `412.0 → 391.9` | `49.60 → 83.37` | `24 → 22` |
| Phased, `5×` | `21.64 → 18.06` | — | `438.9 → 409.9` | `75.50 → 70.69` | `20 → 23` |

- **Diagnosis:** **BCrypt was the top frame in 94.6% of Java samples** in the isolated baseline (`94.1%` at `2×`). Summed JIT compile durations dropped from `5.77 s` to `2.29 s`. At `5×`, phased login $p99$ fell `8.6%` and JVM CPU fell `16.5%`, but registration and list throughput both dropped `13.9%` (whereas `2×` raised registration by `3.4%` and list by `3.7%`). Dropping compiler threads to `2` or disabling logs gave inconsistent $p99$ results.
- **Protocol:** Three alternating JVM pairs per trial (`34,800` measured requests, zero HTTP errors).

## 3. Earlier DB, packaging, and startup measurements

| Build | Identifier | Configuration |
| --- | --- | --- |
| **Original** | `3e1eebd` (Git commit) | Executable JAR, virtual threads |
| **Previous** | `ce35f166b800` (Image) | P0–P3 optimizations, compact headers, Leyden cache, Ubuntu JRE |
| **Revised** | `e95866647b13` (Image) | Same JVM features, fewer DB operations, Alpine JRE |

### Architecture changes and `pg_stat_statements` findings

| Path | Evidence before change | Change applied |
| --- | --- | --- |
| **Registration** | An email lookup borrowed a connection before hashing, then the write borrowed another. | [RegistrationService](../src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/RegistrationService.java) hashes outside the transaction. PostgreSQL enforces `uk_users_email`. [AccountErrorHandler](../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/error/AccountErrorHandler.java) maps this constraint violation to HTTP `409`. Statements dropped from `3` to `2`. |
| **Login** | A join fetched `13` columns and materialized two entities. | [UserRepository](../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/persistence/UserRepository.java) projects `id`, `passwordHash`, and `roleName` into `LoginCredentials` in one `SELECT`. (Explicit read-only transactions on 10 logins dropped `10 → 0`). |
| **List & Auth** | Each list request opened two read-only transactions. | Single-statement credential and role lookups run in autocommit mode. Page and count queries share one read-only transaction. Explicit transactions per 100 lists dropped `200 → 100`, and 300 total SELECTs fell `14.37 → 11.68 ms` DB execution time. |
| **Packaging** | Ubuntu image held a `132.4 MiB` AOT cache (`741.7 MiB` total). | [Dockerfile](../Dockerfile) builds on Temurin 25 Alpine, shrinking the image by **`150.9 MiB`** (to `590.9 MiB`). *Check native/JNI libraries for musl compatibility.* |

### HTTP measurements across revisions

*Short runs (100 measured requests per route, where $p99$ is the second slowest sample):*

| Endpoint | Build comparison | `Requests/s` | $p50$ | $p95$ | $p99$ |
| --- | --- | ---: | ---: | ---: | ---: |
| `POST /auth/register` | Original → Previous | `42.5 → 36.0` | `91.5 → 107.6` | `112.2 → 138.0` | `122.0 → 160.1` |
| `POST /auth/register` | Previous → Revised | `39.5 → 35.9` | `94.9 → 107.7` | `127.3 → 158.3` | `135.3 → 162.8` |
| `POST /auth/login` | Original → Previous | `59.9 → 55.5` | `65.6 → 67.8` | `74.8 → 78.2` | `83.8 → 80.2` |
| `POST /auth/login` | Previous → Revised | `59.0 → 56.2` | `67.7 → 69.2` | `73.4 → 81.3` | `76.1 → 81.9` |
| `GET /users` | Original → Previous | `413.0 → 424.3` | `9.4 → 8.5` | `11.5 → 15.7` | `12.5 → 21.2` |
| `GET /users` | Previous → Revised | `438.2 → 417.2` | `8.4 → 9.7` | `15.0 → 11.1` | `18.8 → 11.9` |

*Longer `--warm` runs (200 measured auth requests, 2,000 list requests):*

| Trial | Endpoint | `Requests/s` | $p50$ | $p95$ | $p99$ | Notes |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| **Previous → Revised** *(default JVM)* | `POST /auth/register` | `47.0 → 40.2` | `83.8 → 94.1` | `103.5 → 136.4` | `109.4 → 150.1` | Peak RSS `451.1 → 438.1 MiB`, acquisitions `6,903 → 6,603`, pinning `6 → 0`. |
| **Previous → Revised** *(default JVM)* | `POST /auth/login` | `60.1 → 61.4` | `65.5 → 63.4` | `82.8 → 86.8` | `87.2 → 95.1` | Login throughput +2.2%, Register −14.5%, CPU `20.98% → 22.19%`. |
| **Previous → Revised** *(default JVM)* | `GET /users` | `896.4 → 896.8` | `4.1 → 4.2` | `6.2 → 6.1` | `7.1 → 6.7` | — |
| **Revised: 12 → 4 JIT threads** *(short)* | `POST /auth/register` | `40.3 → 44.9` | `98.2 → 87.3` | `129.8 → 107.3` | `165.0 → 111.8` | HotSpot defaulted to 12 threads on 16 logical CPUs. Using 4 threads cut RSS `413.8 → 404.5 MiB`. |
| **Revised: 12 → 4 JIT threads** *(short)* | `POST /auth/login` | `61.4 → 60.8` | `64.0 → 65.7` | `72.5 → 71.9` | `76.3 → 73.6` | — |
| **Revised: 12 → 4 JIT threads** *(short)* | `GET /users` | `515.3 → 513.1` | `7.7 → 7.7` | `9.7 → 9.0` | `10.4 → 9.5` | — |
| **Previous → Revised** *(4 JIT, `--warm`)* | `POST /auth/register` | `41.3 → 45.7` | `89.5 → 85.4` | `138.0 → 113.9` | `147.6 → 141.2` | Register throughput **+10.7%**. |
| **Previous → Revised** *(4 JIT, `--warm`)* | `POST /auth/login` | `66.7 → 66.4` | `59.6 → 59.7` | `63.9 → 68.1` | `66.7 → 74.3` | Login $p99$ +11.4% (prompted the threshold trials above). |
| **Previous → Revised** *(4 JIT, `--warm`)* | `GET /users` | `1024.7 → 1060.1` | `3.8 → 3.7` | `5.2 → 4.6` | `6.0 → 5.9` | List throughput **+3.5%**. |

### Startup, memory, and HikariCP metrics

| Metric | Original → Previous | Previous → Revised | Previous → Revised *(4 JIT, `--warm`)* |
| --- | ---: | ---: | ---: |
| Application ready time (s) | **`6.831 → 2.838`** | `2.728 → 2.799` | N/A |
| Docker image size (MiB) | `580.4 → 741.7` | **`741.7 → 590.9`** | `741.7 → 590.9` |
| AOT cache (MiB) | `0 → 132.4` | `132.4 → 132.3` | `132.4 → 132.3` |
| JFR duration (s) | `13 → 10` | `9 → 10` | `19 → 19` |
| JVM CPU usage (% host) | `16.13 → 18.76` | `20.36 → 20.27` | `19.73 → 21.15` |
| BCrypt share of Java samples (%) | `81.04 → 85.73` | `84.06 → 84.04` | `83.81 → 84.30` |
| Peak RSS (MiB) | `410.2 → 435.6` | `432.1 → 413.2` | `463.7 → 430.3` |
| Largest heap observed at GC (MiB) | `87.3 → 115.8` | `116.4 → 116.7` | `117.5 → 115.0` |
| GC cycles / pauses | `26 / 31 → 15 / 17` | `15 / 17 → 14 / 16` | `33 / 35 → 18 / 20` |
| Total GC pause time (ms) | `136.15 → 63.84` | `68.15 → 74.39` | `81.14 → 65.29` |
| Longest GC pause (ms) | `11.04 → 11.17` | `12.37 → 14.83` | `12.10 → 10.05` |
| `VirtualThreadPinned` events per run | `3,0,3 → 3,6,15` | `0,6,0 → 0,0,0` | `3,6,0 → 6,0,0` |
| HikariCP acquisitions | `443 → 553` | `553 → 443` | `6,903 → 6,603` |
| Mean acquisition time (µs) | `41.00 → 35.19` | `32.39 → 42.91` | `9.82 → 8.13` |
| Max acquisition time (ms) | `8.08 → 4.64` | `3.64 → 4.61` | `4.15 → 3.88` |
| Total acquisition time (ms) | `18.16 → 19.46` | `17.91 → 19.01` | `67.77 → 53.69` |
| Active / pending / timeouts at exit | `0 / 0 / 0 → 0 / 0 / 0` | `0 / 0 / 0 → 0 / 0 / 0` | `0 / 0 / 0 → 0 / 0 / 0` |

*(Startup measured on 3 fresh JVMs without profiling after migrations. Earlier pinning occurred during class loading. Zero events in short runs do not rule out pinning under other loads).*

## 4. Isolated feature checks

- **Project Leyden (AOT Cache):** On the previous build, switching from default CDS to the AOT cache cut median startup from `5.878 s` to `3.209 s` (**45.4%**), using the same extracted JAR and compact headers. Docker builds train with `-XX:AOTCacheOutput`, verify with `-XX:AOTMode=on --dry-run`, and serve with `-XX:AOTCache=app.aot`.
- **Project Lilliput (`-XX:+UseCompactObjectHeaders`):** On Temurin `25.0.5`, shallow object size (`Instrumentation.getObjectSize`, excluding referenced strings/arrays) dropped from `32` to `24 bytes` for `UserInfoResponse` and from `24` to `16 bytes` for `RoleDto`. `AccountView` stayed at `32 bytes` due to alignment.
- **Project Loom (Virtual Threads):** Enabled from the original build. The previous build added `keep-alive` in [application.yaml](../src/main/resources/application.yaml) and reused the JWT verifier. Only stable Java 25 features are used.
- **Persistence:** With 1 admin and 2 members, original `GET /users` issued `5` SELECTs, while DTO projection reduced it to `3` (role check, page, and count). Original registration held `1` connection during BCrypt. Both optimized builds held `0`.

</details>

---

## 5. Verification and limits

- Reproduce phased workloads with [scripts/benchmark.py](../scripts/benchmark.py) using [Compare two revisions](benchmark.md#2-compare-two-revisions-before-vs-after).
- The first four trials completed `32,400` measured requests with zero HTTP errors. Original passed `49/49` tests, and both optimized builds passed `67/67` tests (including with `2×` threshold and 4 compiler threads on Java 25). [AccountPersistenceIT](../src/test/java/com/gdsc/boilerplate/springboot/integration/AccountPersistenceIT.java) guards connection counts and projection reads.
- **Environment limits:** Measurements ran on a shared local host. Short local trials cannot predict sustained production throughput. Re-measure latency and CPU under your deployment's CPU quota, memory limit, and request mix before adopting JVM flags.
