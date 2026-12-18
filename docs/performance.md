# JVM startup and profiling

See [the Java 25 LTS optimization results](optimization.md) for the measured
changes, their costs and the baseline commit.

## Run a local comparison

Use a local Docker daemon, Python 3.9+ with its standard library, and JDK 25
for the optional JFR commands. Run from the project root.

```sh
docker build -t boilerplate:bench .
python3 scripts/benchmark.py boilerplate:bench
jfr summary build/benchmark.jfr
jfr view hot-methods build/benchmark.jfr
jfr print --events jdk.VirtualThreadPinned build/benchmark.jfr
```

The script starts a disposable PostgreSQL 16 container. It publishes the
application on a random loopback port, creates a synthetic administrator,
and removes its containers and anonymous volumes on exit. It never reads
the project's `.env` or connects to the Compose database.

The first start applies migrations. The script then compares three fresh JVMs
per mode against the same initialized database. Both modes use the same
extracted JAR, compact headers and JRE. The baseline uses default JVM class
sharing. The other runs require the application AOT cache with
`-XX:AOTMode=on` so an incompatible cache fails the check. The median of
Micrometer's `application.ready.time` is in seconds and excludes Docker startup.

A separate cached run records JFR with the profile settings. Four clients run
10 warm-up requests followed by 100 measured requests per endpoint, in order
of registration, login and listing. The client reports throughput and
nearest-rank p50, p95 and p99 latencies including loopback HTTP. An HTTP error
fails the run. The last two latency samples strongly affect p99 in a run
this small. Repeat on comparable hardware before drawing conclusions.

The recording overwrites `build/benchmark.jfr`. Keep recordings private because
they may contain environment and system properties. Running Gradle clean
deletes the recording.

### Compare two revisions

From the repository root, build the original revision in a temporary directory.
The current working tree stays untouched.

```sh
original=$(mktemp -d)
git archive 3e1eebd | tar -x -C "$original"
docker build -t boilerplate:before "$original"
docker build -t boilerplate:after .
python3 scripts/benchmark.py boilerplate:after boilerplate:before
```

With two images, the script uses each image's own entrypoint and requires
the AOT cache on the new image via `-XX:AOTMode=on`. Supply compatible
images with the same schema, credentials and HTTP contract. It takes three
startup samples and three separate profiled runs per image. It alternates
the order within pairs and removes the benchmark users between runs.
The administrator remains in the disposable database. A failed HTTP request
stops the run. Each profile includes startup, warm-up and the measured requests.

```sh
for file in build/before-*.jfr build/after-*.jfr; do
    echo "$file"
    jfr summary "$file" | grep -E 'VirtualThreadPinned|GarbageCollection|GCPhasePause '
    jfr view gc-pauses "$file"
done
```

Compare medians across the three runs for each metric. The script reports
`VmHWM` in KiB for the JVM process and HikariCP acquisition times in seconds.
JFR output files are overwritten on the next run and may contain credentials.

### Repeat with a longer warm-up

Use the same two images and run the following command after the short test.

```sh
python3 scripts/benchmark.py boilerplate:after boilerplate:before --warm
```

This skips the standalone startup measurements. Each profiled JVM serves
100 warm-up and 200 measured requests for registration, then the same
counts for login. The list endpoint receives 1,000 warm-up and 2,000
measured requests. Four clients run concurrently. Files use the
`build/warm-before-*.jfr` and `build/warm-after-*.jfr` patterns. Each
recording includes the full JVM lifetime. Compare HTTP percentiles within
one test mode because the longer test creates more accounts.

To compare against a previously built image, pass its tag as the second
image argument. The intermediate P0–P3 image in the [report](optimization.md)
was built from an uncommitted working tree. Rebuilding `3e1eebd` provides
the original baseline only.

### JIT compiler threads

Compose forwards `APP_JVM_OPTIONS` to the backend as `JDK_JAVA_OPTIONS`.
The [example environment](../.env.example) sets four compiler threads,
a threshold multiplier of 3.0 and a 192 MiB initial heap. Clear `APP_JVM_OPTIONS` to restore HotSpot
defaults. Retest with the CPU quota used in deployment.
Only set JVM options from trusted configuration. The benchmark uses
standalone Docker containers and ignores Compose configuration.

To reproduce the four-thread trial on the revised build, use a derived
image with the same JRE, JAR and cache. The first comparison uses short
runs. The second exercises both configurations after more warm-up.

```sh
docker build -t boilerplate:jit4 - <<'DOCKERFILE'
FROM boilerplate:after
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4"
DOCKERFILE
python3 scripts/benchmark.py boilerplate:jit4 boilerplate:after
python3 scripts/benchmark.py boilerplate:jit4 boilerplate:after --warm
```

### Login latency and CPU cost

To isolate the [HotSpot compilation threshold](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#advanced-jit-compiler-options-for-java),
keep the compiler count at four on both images. Use the same application
layers and AOT cache. The threshold multiplier delays compilation of less
frequently executed methods. A higher value can slow code that takes longer
to reach optimized machine code.

```sh
docker build -t boilerplate:login2 - <<'DOCKERFILE'
FROM boilerplate:after
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=2.0"
DOCKERFILE
python3 scripts/benchmark.py boilerplate:login2 boilerplate:jit4 --warm
python3 scripts/benchmark.py boilerplate:login2 boilerplate:jit4 --login-only
```

For the 5× sensitivity test, change the multiplier to `5.0`, use a distinct
image tag, and repeat the `--warm` comparison against `boilerplate:jit4`.

The first run keeps the existing registration, login and list workload.
The second skips startup timing and measures successful logins for the
same administrator. Each JVM receives 100 warm-up and 1,000 measured
logins from four clients. The driver checks that each response contains
a token. JFR files use the `build/login-before-*.jfr` and
`build/login-after-*.jfr` patterns.

The driver reads Micrometer's `process.cpu.time` counter immediately
before and after the measured requests. The difference in nanoseconds
divided by the number of logins and by 1,000,000 gives CPU milliseconds
per login. It includes JVM background work such as JIT and GC. PostgreSQL
and client CPU are excluded. JFR's mean JVM CPU utilization covers the
entire recording, including startup. Compare both metrics with throughput.

### GC pauses and concurrent requests

Build `boilerplate:after` and `boilerplate:login2` as above. The latter
runs G1 with the four-thread JIT profile and a 2× compilation threshold.
Use this exact image as the baseline. All variants share the application,
JRE and Leyden cache. Each row in the report uses a fresh baseline.

```sh
docker build -t boilerplate:g1min - <<'DOCKERFILE'
FROM boilerplate:login2
ENV JDK_JAVA_OPTIONS="-XX:CICompilerCount=4 -XX:CompileThresholdScaling=2.0 -Xms256m"
DOCKERFILE
python3 scripts/benchmark.py boilerplate:g1min boilerplate:login2 --mixed
java scripts/GcOverlap.java build/mixed-before-*.jfr build/mixed-after-*.jfr
```

To reproduce the other trials, change the additional JVM flags in the
derived image, give it a distinct tag and replace `boilerplate:g1min`
in the command. Save the JFR and CSV files before repeating a mode.

| Candidate | Extra flags after the JIT options | Mode |
| --- | --- | --- |
| Generational Shenandoah | `-XX:+UseShenandoahGC -XX:ShenandoahGCMode=generational` | `--warm` |
| One concurrent GC worker | `-XX:+UseShenandoahGC -XX:ShenandoahGCMode=generational -Xmx256m -XX:ConcGCThreads=1` | `--mixed` |
| Generational Shenandoah, capped heap | `-XX:+UseShenandoahGC -XX:ShenandoahGCMode=generational -Xmx256m` | `--mixed`, `--warm` |

The `--mixed` driver submits shuffled groups of one registration, five
logins and ten authenticated list requests to a shared pool of four clients.
It uses seed 42 for each phase, 20 warm-up groups and 200 measured groups.
Each registration has a unique email. All logins use the same administrator.
Each route's throughput is its request count divided by the elapsed time
for the whole mix. The route latencies measure HTTP service time from the
client. The `--warm` mode runs the routes in separate phases.

The CSV next to each mixed JFR file contains only the start time and elapsed
nanoseconds of each measured login. Run the driver on the Docker host so
the client and JVM share a clock. The Java 25 helper compares the ten
slowest logins and the p99 observation with top-level `jdk.GCPhasePause` intervals.
For 1,000 samples, nearest-rank p99 is the eleventh slowest.
An overlap indicates that a pause occurred during the HTTP request. It
does not attribute the entire delay to GC. Use `jfr view gc-pauses` for
the full pause distribution. Each run overwrites files for the same mode.

### Peak RSS and login percentiles

Use the previous 256 MiB image (`boilerplate:g1min`) as the control. Build
both candidates from the same application layers. Keep each run's files in
a separate directory so the next comparison preserves the recordings.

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

The second 192 MiB run reverses the order within each pair while keeping the
same control and candidate labels. For each image, take the median of six
per-JVM results. Divide `VmHWM` by 1,024 for MiB. Sort each login CSV by
elapsed nanoseconds and use observations 950 and 990 (one-based) for p95
and p99. Compare the highest per-run p99 as well as the median.

## Java 25 runtime choices

**Lilliput.** Gradle tests, `bootRun` and the Docker image opt in to
[compact object headers](https://inside.java/2025/10/20/jdk-25-performance-improvements/)
on HotSpot. Object alignment matters. For example, a local Temurin 25 run
measured shallow sizes of 32 and 24 bytes for `UserInfoResponse` with the
flag off and on respectively. `AccountView` stayed at 32 bytes. These sizes
exclude referenced objects. Compare heap use under your workload before
changing memory limits.

**Loom.** Spring Boot handles HTTP requests on virtual threads. Its
[keep-alive setting](https://docs.spring.io/spring-boot/reference/features/spring-application.html#features.spring-application.virtual-threads)
keeps the process alive even when only daemon threads remain. The HTTP
integration test checks the actual handler thread against the configured
setting. To repeat it with platform threads, run
`VIRTUAL_THREADS_ENABLED=false ./gradlew test --rerun-tasks --tests '*SecurityPolicyIT.publicRead*'`.
Inspect the JFR events above for time spent waiting on class initialization.
The application builds a [thread-safe verifier](https://www.javadoc.io/static/com.auth0/java-jwt/4.6.2/com/auth0/jwt/JWTVerifier.html)
once at startup. Every request still verifies its own JWT and reads the
current role. Restart to apply signing settings. BCrypt remains CPU-bound.

Keep transactional JPA operations on the request thread. The application uses
Java 25 LTS production features and standard records throughout.

## Leyden in the container

The [Dockerfile](../Dockerfile) follows the [Spring Boot cache training procedure](https://docs.spring.io/spring-boot/reference/packaging/aot-cache.html).
Training runs on the runtime JRE without network access. The temporary
credentials, disabled Liquibase and offline Hibernate settings apply only to
the training process. The JVM learns classes and method profiles through
context refresh. This training excludes live SQL and HTTP requests. The build
executes a strict JVM dry run against the generated cache so class-path or
module mismatches fail the build. Runtime deployments still require the database, a real
JWT key and normal migration and schema checks.

Training and serving use the same `-XX:+UseCompactObjectHeaders` and
`--add-modules=jdk.jfr` flags. Including JFR in both module graphs lets you
start a recording without invalidating the cache. Rebuild the cache whenever
the application, class path, JRE or target platform changes. The cache adds
an image layer and training time. See the [JDK 25 AOT options](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#ahead-of-time-cache).

If the runtime cannot use a cache, the normal JVM auto mode allows fallback.
Check startup logs with `JAVA_TOOL_OPTIONS=-Xlog:aot=info`. For a manual
baseline override the Docker entrypoint with `java` and pass
`--add-modules=jdk.jfr -XX:+UseCompactObjectHeaders -jar spring-boot-boilerplate.jar`.

## Inspect the connection pool

Only health is exposed by default. For a trusted environment set
`MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,metrics` in the backend
process. The benchmark supplies this setting automatically. Keep network
access restricted. Both the list at `/actuator/metrics` and each named
metric require an ADMIN bearer token.

[Spring Boot's Micrometer integration](https://docs.spring.io/spring-boot/reference/actuator/metrics.html)
reports active, idle, pending and maximum connections, acquisition times
and timeout counts. The script prints end-of-run snapshots. Sample during
load to catch short queues. Compare `hikaricp.connections.pending`,
`hikaricp.connections.acquire`, `hikaricp.connections.timeout` and
`http.server.requests` before changing the pool size. Virtual threads allow
more waiting callers while CPU and database connections remain finite.
