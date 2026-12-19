# Performance Architecture

> **Summary:** This service uses synchronous Spring MVC, Spring Security, and JPA on Java 25. Its core design principle is **controlling when a request holds scarce resources** (database connections and CPU):
> - **Registration (`POST /auth/register`):** Computes the CPU-heavy BCrypt hash *before* borrowing a database connection.
> - **Login (`POST /auth/login`):** Reads credentials and *immediately releases* the connection before verifying the password.
> - **Authenticated reads (`GET /users`):** Runs a fresh role lookup per request so role changes and account deletions take effect immediately.

See measured results in [Optimization report](optimization.md) and reproduction steps in [Benchmarking guide](benchmark.md).

---

## 1. Request execution and capacity fundamentals

Below are the execution paths for the three main routes. Brackets `[...]` mark database operations. Note that the bearer authentication filter and the controller can check out separate connections.

```text
POST /auth/register   validate → BCrypt hash → [member role + insert] → response
POST /auth/login      validate → [credentials] → BCrypt verify → sign JWT
GET  /users           verify JWT → [current role] → authorize → [page + optional count] → JSON
```

### Latency, throughput, and percentiles ($p50, p95, p99$)

- **End-to-end latency** is the total time from request arrival to response completion. It includes CPU execution time plus wait time (OS scheduling, network I/O, database locks, and connection pool queues).
- **Throughput** is completed requests per second (`requests/s`). The busiest resource caps maximum sustainable throughput. Near saturation, queueing time spikes even when the work per request stays constant. That is why a faster SQL query barely changes login latency when BCrypt verification consumes most of the CPU.
- **What $p50$, $p95$, and $p99$ mean (Nearest-Rank formula):** Averages (means) hide rare spikes behind thousands of fast requests. To measure tail latency accurately, sort $N$ latency samples in ascending order ($t_1 \le t_2 \le \dots \le t_N$) and compute the rank for percentile $k$:
  $$\text{rank}(p_k) = \left\lceil \frac{k}{100} \times N \right\rceil$$
  - **$p50$ (Median):** 50% of requests finish at or below this latency. Shows typical user experience.
  - **$p95$:** 95% of requests finish at or below this latency.
  - **$p99$:** 99% of requests finish at or below this latency. For $N = 1,000$ samples, $p99$ is observation $\lceil 0.99 \times 1000 \rceil = 990$ (the 11th slowest request).
  - **Role of $p99$:** Detects rare stalls caused by GC pauses, lock contention, or CPU throttling. **Do not sum stage $p99$ values** to estimate total $p99$ because different requests can hit delays at different stages. Instead, correlate individual slow requests with database waits, CPU load, and JVM pauses over the same time window.

### Virtual threads (Project Loom) and blocking I/O

[Spring Boot](https://docs.spring.io/spring-boot/reference/features/spring-application.html#features.spring-application.virtual-threads) enables virtual request threads via `spring.threads.virtual.enabled`. [application.yaml](../src/main/resources/application.yaml) sets `VIRTUAL_THREADS_ENABLED` to `true` by default and sets `spring.main.keep-alive=true` (required because virtual threads are daemon threads and would let the JVM exit).

How [Project Loom](https://docs.oracle.com/en/java/javase/25/core/virtual-threads.html) behaves on this stack:
- The JVM schedules lightweight **virtual threads** onto OS platform threads called **carriers**.
- **During blocking I/O (such as a JDBC socket read):** The virtual thread unmounts and frees its carrier thread for another request. However, the suspended request **still owns its JDBC connection** until the application closes or commits it.
- **During CPU-bound work (such as BCrypt):** The virtual thread stays mounted on its carrier thread for the entire calculation.
- **Capacity takeaway:** Virtual threads prevent thread exhaustion during I/O waits, but they **cannot increase CPU capacity** or the number of concurrent queries PostgreSQL can execute.

Each transaction stays bound to its calling thread to preserve Spring's thread-local transaction context. HikariCP bounds active database connections (using the library default pool size). Under traffic spikes, excess requests queue in memory, increasing live heap usage.

### Transaction boundaries and Little's Law

Apply [Little's law](https://www.columbia.edu/~ww2040/4615S15/LittlesLawNotes012715.pdf) to the window between borrowing a HikariCP connection and returning it:

$$L = \lambda \times W$$

- $L$: Average number of occupied database connections.
- $\lambda$: Completed checkouts per second (`checkouts/s`).
- $W$: Mean connection **hold time** in seconds.

**Example (one connection checkout per request):**
- At $\lambda = 100\text{ req/s}$ and $W = 50\text{ ms} = 0.05\text{ s}$, the service occupies $L = 100 \times 0.05 = \mathbf{5}$ connections on average.
- Cutting hold time to $W = 5\text{ ms} = 0.005\text{ s}$ drops occupancy to $L = 100 \times 0.005 = \mathbf{0.5}$ connections.
*(Pool sizing must also include headroom for traffic bursts and stay within PostgreSQL's total connection budget across all replicas).*

Distinguish two HikariCP metrics:
1. **Acquisition time:** How long a request waits in the queue to borrow a connection.
2. **Hold time:** How long the request keeps that connection checked out.

If acquisition time rises, inspect transaction boundaries, slow SQL, and row locks **before** raising the pool size. A larger pool often just moves the bottleneck queue from the application into PostgreSQL.

---

## 2. Request-path design decisions

### Registration (`POST /auth/register`)
- **Hash outside the transaction:** [RegistrationService][registration] computes the [BCrypt hash][bcrypt] before entering `TransactionTemplate.execute`. The database transaction only loads the seeded `MEMBER` role and inserts the new row. This keeps CPU-bound password hashing from inflating connection hold time.
- **Let PostgreSQL arbitrate uniqueness:** Checking email existence with a separate `SELECT` adds a network round trip and still leaves a race window before `INSERT`. Instead, PostgreSQL enforces [`uk_users_email`][schema] on insert. [RegistrationService][registration] calls `userRepository.save(user)`. [AccountErrorHandler][errors] maps a violation of this constraint to HTTP `409 EMAIL_ALREADY_EXISTS`.
- **Trade-off:** Duplicate registration attempts still pay the CPU cost of hashing the password.

### Login and bearer authentication (`POST /auth/login` & filter)
- **Minimal column projection:** [AccountUserDetailsService][details] queries by email using a [constructor projection][queries] (`LoginCredentials`) that fetches only `id`, `passwordHash`, and `roleName`. Hibernate builds the object directly without loading full `User` or `Role` entities. Using the immutable account `id` as the principal lets [LoginService][login] sign the JWT without a second query.
- **Protect BCrypt work factor:** [BCrypt](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) intentionally makes password checks slow to resist brute-force attacks. The design removes database work around the check without weakening the encoder cost. Because BCrypt dominates CPU time, **CPU milliseconds per successful login** is the key metric here.
- **Verifier reuse and fresh role checks:** [JwtTokens][tokens] builds the HMAC signer and verifier once at startup (changing signing config requires a restart). On every protected request, [JwtAuthFilter][filter] reads the user's current role by ID before authorization. This costs one extra single-row lookup, prevents stale role caches, and immediately rejects tokens for deleted accounts.

### Listing accounts and JSON serialization (`GET /users`)
- **Read-only projection:** [AccountListService][list] opens a read-only transaction and runs a [JPQL query][queries] that joins `role` and constructs an `AccountView` per row. This avoids managed Hibernate entities and N+1 role queries. Note that [Spring Data projections](https://docs.spring.io/spring-data/jpa/reference/repositories/projections.html) still allocate result objects on the heap before the [controller][controller] maps them to response DTOs.
- **No lazy loading in web layer:** With `spring.jpa.open-in-view=false`, the service must load every field needed for JSON serialization before returning.
- **Deterministic pagination and limits:** The response includes an exact `total`, so Spring Data runs a `COUNT` query when needed. Sorting by unique `id` keeps page order deterministic on a static dataset. [Pagination][pagination] caps `page_size` at `100` by default and rejects offsets past the JPA integer limit, bounding memory per request. *Note:* PostgreSQL still scans [skipped rows](https://www.postgresql.org/docs/16/queries-limit.html) on deep offsets, and concurrent writes can shift page boundaries.

### Concurrent updates and deletion
- **Dirty-field optimistic locking for updates:** [User][user] combines `@DynamicUpdate` with Hibernate's [dirty-field optimistic locking](https://docs.hibernate.org/orm/7.4/userguide/html_single/). Updates write only changed columns and verify their previous values in the SQL `WHERE` clause (excluding the [audit timestamp][audit], which changes on every write).
  - Concurrent updates to **different fields** (such as `full_name` and `role_id`) both commit.
  - Concurrent updates to the **same field** trigger a conflict rollback (`409`).
  - Hibernate detects changes to the managed user and automatically flushes them before the profile and admin services read the [account projection][queries]. This query includes concurrent edits to other fields in the response.
- **Pessimistic write lock for deletion:** [AccountAdminService][admin] takes a pessimistic write lock before checking whether the target account is an admin. This serializes deletion against role promotion and may block concurrent writers. [ProfileConcurrencyIT][concurrency] verifies both commit orders.

---

## 3. JVM lifecycle and memory tuning (Java 25)

### Startup and warm-up (Project Leyden AOT cache)
- The [Dockerfile](../Dockerfile) extracts the executable JAR and trains a [Project Leyden AOT cache](https://docs.spring.io/spring-boot/reference/packaging/aot-cache.html) on the runtime JRE. HotSpot reuses class loading, linking, and Java 25 [method profiles](https://inside.java/2025/10/20/jdk-25-performance-improvements/) to guide JIT compilation, while continuing to optimize hot code during live traffic.
- **Training boundary:** Training stops right after Spring context refresh with networking disabled. It skips Liquibase migrations, schema validation, and JDBC metadata discovery. Live SQL, HTTP paths, and BCrypt still require runtime warm-up, and database migrations still affect startup readiness.
- **Build checks and fallback:** Training, dry-run validation (`-XX:AOTMode=on --dry-run`), and serving share the same extracted classpath, compact headers, and `jdk.jfr` module. The entrypoint falls back to normal startup if the cache is incompatible. Rebuild the cache whenever the app, JRE, or target architecture changes.

### JIT compilation and CPU contention
JIT compiler threads share the container CPU quota with request threads (BCrypt) and GC workers. The [Compose example](../.env.example) limits compiler concurrency and delays initial compilation using these [HotSpot options](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#advanced-jit-compiler-options-for-java):

| Option | Design decision | Trade-off |
| --- | --- | --- |
| `-XX:CICompilerCount=4` | Caps concurrent compiler threads at 4 on the measured 16-thread host (down from default 12). | A busy compile queue can delay peak optimization for some methods. |
| `-XX:CompileThresholdScaling=3.0` | Triples invocation thresholds so infrequently called methods stay longer in early execution tiers. | A method that becomes hot later takes longer to reach full optimization. |

[Earlier compiler trials](optimization.md#2-earlier-jit-tuning-and-login-cpu-measurements) showed why login metrics alone are misleading: a `5×` threshold improved login $p99$ but cut registration and list throughput by `13.9%` in phased runs. The Compose example pairs `3×` with a `192 MiB` initial heap (changed together in mixed-load tests, so individual flag effects are not isolated).

### Object layout, heap, and Peak RSS

- **Compact object headers ([Project Lilliput](https://docs.oracle.com/en/java/javase/25/gctuning/other-considerations.html)):** `-XX:+UseCompactObjectHeaders` shrinks HotSpot object headers to 64 bits. This lowers allocation bytes for small DTOs, though alignment padding can absorb the saving on some shapes ([isolated layout checks](optimization.md#4-isolated-feature-checks)).
- **G1 GC and `-Xms192m`:** The measured JVM defaults to [G1 GC](https://docs.oracle.com/en/java/javase/25/gctuning/garbage-first-g1-garbage-collector1.html), which divides the heap into regions and evacuates live objects during brief stop-the-world pauses while marking concurrently.
  - The Compose example sets initial/minimum heap to `-Xms192m` and lets HotSpot manage max heap, collector choice, and worker counts.
  - Why alternatives lost: `256 MiB` retained higher resident memory, and `160 MiB` saved more memory but increased login $p95$. **Generational Shenandoah** cut GC pauses sharply, but increased mixed-load login $p99$ and resident memory ([GC comparison](optimization.md#11-g1-vs-generational-shenandoah)).
- **Peak RSS vs. Java heap:** Never size a container memory limit to the Java heap alone. Total process resident memory (**Peak RSS**) includes off-heap regions:
  $$\text{Peak RSS} \approx \text{Java Heap} + \text{Metaspace} + \text{JIT Code Cache} + \text{Thread Stacks} + \text{Native Memory}$$

---

## 4. Where each setting applies

Assuming no external overrides, each launch mode enables these defaults:

| Launch path | Compact headers | AOT cache (`app.aot`) | JIT and heap profile |
| --- | --- | --- | --- |
| [Gradle](../build.gradle.kts) (`test`, `bootRun`) | Enabled | None | JVM defaults |
| Standalone `java -jar` | JVM default | None | JVM defaults |
| [Docker image](../Dockerfile) | Enabled | Enabled | JVM defaults |
| [Compose](../docker-compose.yml) + `.env.example` | Enabled | Enabled | `CICompilerCount=4`, `CompileThresholdScaling=3.0`, `-Xms192m` |

Compose passes `APP_JVM_OPTIONS` to the backend as `JDK_JAVA_OPTIONS`. Clearing `APP_JVM_OPTIONS` removes the three example flags while keeping compact headers and the AOT cache. Virtual threads come from Spring configuration (`application.yaml`) and apply independently.

---

## 5. How to evaluate performance changes

| Symptom | Evidence to compare | Interpretation |
| --- | --- | --- |
| **Slow readiness** | AOT activation log, Spring startup time, migration duration | AOT cache cannot eliminate Liquibase or database startup checks. |
| **Slow login at high CPU** | CPU ms/login, BCrypt JFR samples, JIT activity, CPU throttling | More virtual threads increase CPU contention without speeding up BCrypt. |
| **Requests waiting for DB** | `hikaricp.connections.pending`, `acquire`, transaction duration, DB locks | Separate connection demand from connection hold time before enlarging the pool. |
| **High Peak RSS** | Heap used/committed, process `VmHWM`, container memory limit | Check whether growth comes from retained heap or native memory before changing heap flags. |
| **High $p99$ with GC pauses** | GC pause timestamps vs. HTTP request intervals from the same run | A startup pause cannot explain a later login. Timestamp overlap alone does not prove causality. |

Automated guardrails protect these decisions across refactors. [AccountPersistenceIT][persistence] verifies out-of-transaction hashing, single-connection registration, and projection-only reads. [SecurityPolicyIT][policy] verifies the virtual thread setting. Always re-measure latency and capacity under your target CPU quota, memory limit, dataset size, and traffic mix.

[registration]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/RegistrationService.java
[bcrypt]: ../src/main/java/com/gdsc/boilerplate/springboot/bootstrap/PasswordEncoderConfig.java
[schema]: ../src/main/resources/db/changelog/sql/002-create-users-table.sql
[errors]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/error/AccountErrorHandler.java
[details]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/login/AccountUserDetailsService.java
[queries]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/persistence/UserRepository.java
[login]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/LoginService.java
[tokens]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/token/JwtTokens.java
[filter]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/bearer/JwtAuthFilter.java
[list]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/AccountListService.java
[controller]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/admin/AccountListController.java
[pagination]: ../src/main/java/com/gdsc/boilerplate/springboot/shared/http/Pagination.java
[user]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/domain/model/User.java
[audit]: ../src/main/java/com/gdsc/boilerplate/springboot/shared/persistence/BaseEntity.java
[admin]: ../src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/AccountAdminService.java
[concurrency]: ../src/test/java/com/gdsc/boilerplate/springboot/integration/ProfileConcurrencyIT.java
[persistence]: ../src/test/java/com/gdsc/boilerplate/springboot/integration/AccountPersistenceIT.java
[policy]: ../src/test/java/com/gdsc/boilerplate/springboot/integration/SecurityPolicyIT.java
