# Benchmarking and Profiling Guide

> **Summary:** Use this guide to reproduce the measurements in [Optimization report](optimization.md). The driver (`scripts/benchmark.py`) starts a disposable PostgreSQL 16 container, sends synthetic HTTP load to the backend container, and collects Java Flight Recorder (`.jfr`) traces. It ignores Docker Compose and `.env`.

**Prerequisites (run from the repository root):** A running Docker daemon, Python 3.9+, and JDK 25 (for `jfr` analysis).

| Question to verify | Workload mode | What is compared |
| --- | --- | --- |
| Does the AOT cache speed up startup? | [Single image](#1-run-a-local-single-image-comparison) | Default CDS vs. Project Leyden AOT cache |
| Did code changes affect throughput? | [Two revisions](#2-compare-two-revisions-before-vs-after) | Short run or phased warm-up (`--warm`) |
| How much CPU does each login use? | [Login only](#login-latency-and-cpu-cost---login-only) | CPU milliseconds per successful login |
| Do GC pauses overlap slow logins? | [Mixed traffic](#gc-pauses-and-concurrent-requests---mixed) | JFR pause intervals vs. HTTP timestamps |
| What changes with the Compose flags? | [Peak RSS & percentiles](#peak-rss-and-login-percentiles) | `256 MiB, 2×` vs. `192 MiB, 3×` |

> **Rules and security:** Pass the **candidate** image first and the **control** image second. Run one comparison at a time on the same host. **Keep `.jfr` files private and delete them after analysis** because JFR recordings can capture environment variables, system properties, and credentials.

---

## 1. Run a local single-image comparison

This check verifies whether the Project Leyden AOT cache shortens startup for the current build and captures one JFR profile.

```sh
docker build -t boilerplate:bench .
python3 scripts/benchmark.py boilerplate:bench
jfr summary build/benchmark.jfr
jfr view hot-methods build/benchmark.jfr
jfr print --events jdk.VirtualThreadPinned build/benchmark.jfr
```

### How the driver collects metrics
- **Isolated environment:** The script starts a disposable PostgreSQL 16 container, binds the app to a random loopback port (`127.0.0.1`), creates a synthetic admin user, and deletes all containers and anonymous volumes on exit.
- **Startup timing (`application.ready.time`):** The first start runs database migrations. The script then starts **three fresh JVMs per mode** against that initialized database (sharing the same extracted JAR, compact headers, and JRE). One mode uses default class sharing. The other enforces `-XX:AOTMode=on` so an invalid cache fails fast. The reported metric is the **median** of Micrometer's `application.ready.time` (in seconds, excluding Docker startup).
- **JFR load profile:** A separate AOT-cached run records JFR while four clients send **10 warm-up** and **100 measured** requests per route, in order: Register $\rightarrow$ Login $\rightarrow$ List users.
  - The driver reports throughput (`requests/s`) and nearest-rank $p50$, $p95$, and $p99$ latencies (including loopback HTTP). Any HTTP error fails the run.
  - *Small-sample caveat:* With 100 samples, the final two slow requests strongly skew $p99$. Repeat on comparable hardware before drawing conclusions.
  - Each run overwrites `build/benchmark.jfr`. Running `./gradlew clean` deletes it.

---

## 2. Compare two revisions (Before vs. After)

From the repository root, export an older commit (for example, `3e1eebd`) into a temporary directory so your working tree stays clean, then compare both images:

```sh
original=$(mktemp -d)
git archive 3e1eebd | tar -x -C "$original"
docker build -t boilerplate:before "$original"
docker build -t boilerplate:after .
python3 scripts/benchmark.py boilerplate:after boilerplate:before
```

- **Paired execution:** Both images must share the same database schema, admin credentials, and HTTP contract. The script runs **three startup samples** and **three profiled runs** per image, alternating order within pairs to cancel host noise, and removes test users between runs.
- **Reported metrics:** Compare **medians** across the three runs. The output includes `VmHWM` (peak process RSS in KiB, divide by `1,024` for MiB) and HikariCP connection acquisition times in seconds.
- Inspect virtual thread pinning and GC pauses across all recordings (`build/before-*.jfr`, `build/after-*.jfr`):

```sh
for file in build/before-*.jfr build/after-*.jfr; do
    echo "$file"
    jfr summary "$file" | grep -E 'VirtualThreadPinned|GarbageCollection|GCPhasePause '
    jfr view gc-pauses "$file"
done
```

### Repeat with a longer warm-up (`--warm`)

The default run is short. To measure after more JIT optimization, add `--warm`:

```sh
python3 scripts/benchmark.py boilerplate:after boilerplate:before --warm
```

- Skips standalone startup timing, though JFR still records from JVM launch.
- Four concurrent clients send **100 warm-up + 200 measured** requests for Register, **100 + 200** for Login, and **1,000 + 2,000** for List users.
- Outputs use `build/warm-before-*.jfr` and `build/warm-after-*.jfr`. Compare HTTP percentiles only within the same mode because `--warm` inserts more accounts into the database.

*(To compare against a previously built image, pass its tag as the second argument. Intermediate P0–P3 images in the report came from an uncommitted tree, so `git archive 3e1eebd` reproduces the original baseline only).*

---

## 3. Advanced JVM, CPU, GC, and RSS trials

The trials below create derived Docker images with `JDK_JAVA_OPTIONS` baked in so the benchmark driver applies identical JVM flags on every run (in Compose, `APP_JVM_OPTIONS` forwards to `JDK_JAVA_OPTIONS`).

### JIT compiler thread count (`-XX:CICompilerCount=4`)

```sh
docker build -t boilerplate:jit4 - <<'DOCKERFILE'
FROM boilerplate:after
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4"
DOCKERFILE
python3 scripts/benchmark.py boilerplate:jit4 boilerplate:after
python3 scripts/benchmark.py boilerplate:jit4 boilerplate:after --warm
```

### Login latency and CPU cost (`--login-only`)

To isolate the [HotSpot compilation threshold](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#advanced-jit-compiler-options-for-java), fix compiler threads at four and keep the same AOT cache on both images (higher multipliers delay JIT compilation of cold methods):

```sh
docker build -t boilerplate:login2 - <<'DOCKERFILE'
FROM boilerplate:after
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=2.0"
DOCKERFILE
python3 scripts/benchmark.py boilerplate:login2 boilerplate:jit4 --warm
python3 scripts/benchmark.py boilerplate:login2 boilerplate:jit4 --login-only
```

*(For the `5×` sensitivity trial, change `2.0` to `5.0`, use a distinct tag, and re-run `--warm` against `boilerplate:jit4`).*

**How `--login-only` computes CPU per login:**
1. Four clients send **100 warm-up + 1,000 measured** logins as the seeded admin (verifying each response includes a token), writing `build/login-before-*.jfr` and `build/login-after-*.jfr`.
2. The driver reads Micrometer's `process.cpu.time` counter before and after the 1,000 measured logins:
   $$\text{CPU ms / login} = \frac{\Delta\text{process.cpu.time (ns)}}{\text{successful logins} \times 1,000,000}$$
   *(This includes JVM background work such as JIT and GC, and excludes PostgreSQL and client CPU. JFR CPU use averages over the full recording including startup).*

### GC pauses and concurrent requests (`--mixed`)

Use `boilerplate:login2` (G1 GC, 4 compiler threads, `2×` JIT threshold) as the control for heap and GC comparisons:

```sh
docker build -t boilerplate:g1min - <<'DOCKERFILE'
FROM boilerplate:login2
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=2.0 -Xms256m"
DOCKERFILE
python3 scripts/benchmark.py boilerplate:g1min boilerplate:login2 --mixed
java scripts/GcOverlap.java build/mixed-before-*.jfr build/mixed-after-*.jfr
```

To reproduce the **Generational Shenandoah** trials, replace the extra JVM flags in the Dockerfile using this table and save `.jfr`/`.csv` files before reusing a mode:

| Candidate | Extra JVM flags after JIT options | Mode |
| --- | --- | --- |
| Generational Shenandoah (default heap) | `-XX:+UseShenandoahGC -XX:ShenandoahGCMode=generational` | `--warm` |
| Shenandoah, 1 concurrent GC worker | `-XX:+UseShenandoahGC -XX:ShenandoahGCMode=generational -Xmx256m -XX:ConcGCThreads=1` | `--mixed` |
| Shenandoah, capped 256 MiB heap | `-XX:+UseShenandoahGC -XX:ShenandoahGCMode=generational -Xmx256m` | `--mixed`, `--warm` |

**How `--mixed` and `GcOverlap.java` work:**
- **Mixed traffic ratio:** Using fixed seed `42`, four clients execute shuffled groups of **1 Register : 5 Login : 10 List** requests — **20 warm-up groups** (320 requests) followed by **200 measured groups** (3,200 requests: 200 register, 1,000 login, 2,000 list). Route throughput equals each route's count divided by total mix elapsed time.
- **GC overlap check (`scripts/GcOverlap.java`):** Each `--mixed` JFR file has a paired CSV recording the start time and duration (ns) of every measured login (run the driver on the Docker host so client and JVM share one clock). The helper compares the **10 slowest logins** and the **$p99$ observation** (for 1,000 samples, nearest-rank $p99$ is the **11th slowest**) against top-level `jdk.GCPhasePause` intervals. *Overlap means a GC pause happened during the request, not that GC caused the full delay.* Run `jfr view gc-pauses` for full pause distributions.

### Peak RSS and login percentiles

Compare the old `256 MiB, 2×` control (`boilerplate:g1min`) against `160 MiB, 2×` and the current `.env.example` profile (`boilerplate:rss192jit3`: `192 MiB, 3×`). Store each batch in a separate directory so recordings are preserved:

```sh
docker build -t boilerplate:rss160 - <<'DOCKERFILE'
FROM boilerplate:login2
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=2.0 -Xms160m"
DOCKERFILE
docker build -t boilerplate:rss192jit3 - <<'DOCKERFILE'
FROM boilerplate:login2
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=3.0 -Xms192m"
DOCKERFILE
driver="$PWD/scripts/benchmark.py"
results=$(mktemp -d)
for image in rss160 rss192jit3; do
    mkdir "$results/$image"
    (cd "$results/$image" && python3 "$driver" "boilerplate:$image" boilerplate:g1min --mixed)
done
sed 's/\[first, second, second, first, first, second\]/[second, first, first, second, second, first]/' \
    "$driver" > "$results/reverse.py"
(cd "$results" && python3 reverse.py boilerplate:rss192jit3 boilerplate:g1min --mixed)
java scripts/GcOverlap.java "$results"/*/build/*.jfr "$results"/build/*.jfr
```

- The `sed` command generates a temporary driver that **reverses pair order** for the second `rss192jit3` batch, yielding **6 per-JVM runs per profile** (while `rss160` has 3 per image).
- **Metric calculations:** Divide `VmHWM` (KiB) by `1,024` for Peak RSS (MiB). Sort each login CSV by elapsed nanoseconds and take 1-based rows **950** ($p95$) and **990** ($p99$). Compare both medians and the worst per-run $p99$.

---

## 4. Verify runtime assumptions

- **AOT cache diagnostics:** Set `JAVA_TOOL_OPTIONS=-Xlog:aot=info` on a container run to inspect cache loading. To run the extracted JAR **without** the AOT cache, override the entrypoint with `java --add-modules=jdk.jfr -XX:+UseCompactObjectHeaders -jar spring-boot-boilerplate.jar`.
- **Virtual thread toggle:** [SecurityPolicyIT](../src/test/java/com/gdsc/boilerplate/springboot/integration/SecurityPolicyIT.java) verifies which thread type serves real HTTP requests. Run both modes:

```sh
VIRTUAL_THREADS_ENABLED=true ./gradlew test --rerun-tasks --tests '*SecurityPolicyIT.publicRead*'
VIRTUAL_THREADS_ENABLED=false ./gradlew test --rerun-tasks --tests '*SecurityPolicyIT.publicRead*'
```

---

## 5. Inspect the HikariCP connection pool

Only `/actuator/health` is exposed by default. In a trusted environment, set `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,metrics` (the benchmark script enables this automatically).

- **Access control:** Restrict network access. Both `/actuator/metrics` and individual metric endpoints require an `ADMIN` bearer token.
- **Metrics to monitor ([Spring Boot Micrometer](https://docs.spring.io/spring-boot/reference/actuator/metrics.html)):** The benchmark prints end-of-run snapshots, so sample continuously during load tests to catch brief queues. Inspect these metrics **before** raising pool size:
  - `hikaricp.connections.pending`: Callers waiting for a connection.
  - `hikaricp.connections.acquire`: Connection wait latency.
  - `hikaricp.connections.timeout`: Failed connection acquisitions.
  - `http.server.requests`: Request throughput and latency.
  *(Virtual threads allow more concurrent waiting callers, while CPU and database connections remain finite).*
