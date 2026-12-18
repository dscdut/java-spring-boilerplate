"""Compare JVM startup and profile a disposable copy of the Docker application."""

import argparse
import csv
import json
import secrets
import subprocess
import time
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from pathlib import Path
from random import Random
from statistics import median
from urllib.request import Request, urlopen


def docker(*args):
    return subprocess.check_output(["docker", *args], text=True).strip()


@contextmanager
def container(*args):
    cid = docker("run", "-d", *args)
    try:
        yield cid
    finally:
        docker("rm", "-fv", cid)


def mixed_requests(batches, offset=0):
    # Each group has one registration, five logins and ten authenticated reads.
    requests = []
    rng = Random(42)
    for i in range(offset + 1, offset + batches + 1):
        group = [("register", i)] + [("login", i)] * 5 + [("users", i)] * 10
        rng.shuffle(group)
        requests.extend(group)
    return requests


def report(name, ms, elapsed):
    ms.sort()
    count = len(ms)
    percentiles = ", ".join(f"p{p} {ms[(count * p - 1) // 100]:.1f} ms" for p in (50, 95, 99))
    print(f"{name}: {count / elapsed:.1f} req/s, {percentiles}")


def workloads(mode, routes):
    if mode == "mixed":
        yield mixed_requests(20), mixed_requests(200, offset=20), routes
        return
    for name in ["login"] if mode == "login" else routes:
        skip, count = 10, 100
        if mode == "login":
            skip, count = 100, 1000
        elif mode == "warm":
            skip, count = (1000, 2000) if name == "users" else (100, 200)
        jobs = [(name, i) for i in range(1, skip + count + 1)]
        yield jobs[:skip], jobs[skip:], [name]


def benchmark(image, before=None, mode=None):
    password = secrets.token_hex(24)
    # Share a network namespace so only the HTTP port is published, on loopback.
    with container(
        "-p", "127.0.0.1::8080", "-e", f"POSTGRES_PASSWORD={password}", "postgres:16-alpine"
    ) as db:
        docker(
            "exec",
            db,
            "timeout",
            "60",
            "sh",
            "-c",
            "until pg_isready -h 127.0.0.1 -U postgres; do sleep 1; done",
        )
        base = "http://" + docker("port", db, "8080/tcp")
        common = [
            "--network",
            f"container:{db}",
            "-e",
            "POSTGRES_DB=postgres",
            "-e",
            "POSTGRES_USER=postgres",
            "-e",
            f"POSTGRES_PASSWORD={password}",
            "-e",
            "JWT_SECRET=" + secrets.token_hex(32),
            "-e",
            "MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,metrics",
        ]

        def request(path, body=None, token=None):
            headers = {"Content-Type": "application/json"}
            if token:
                headers["Authorization"] = "Bearer " + token
            data = json.dumps(body).encode() if body else None
            with urlopen(Request(base + path, data, headers), timeout=15) as response:
                return json.load(response)

        def ready(app):
            for _ in range(240):
                try:
                    if request("/actuator/health")["status"] == "UP":
                        return
                except OSError:
                    if docker("inspect", "-f", "{{.State.Running}}", app) != "true":
                        break
                time.sleep(0.25)
            raise RuntimeError(docker("logs", "--tail", "25", app))

        def register(i):
            return request(
                "/auth/register",
                {
                    "full_name": "Benchmark User",
                    "email": f"user{i}@example.test",
                    "password": "Example123",
                    "confirm_password": "Example123",
                },
            )

        def login():
            result = request(
                "/auth/login", {"email": "user0@example.test", "password": "Example123"}
            )
            if not result["data"]["token"]:
                raise RuntimeError("Login returned an empty token")
            return result

        def metric(name):
            return {
                m["statistic"]: m["value"]
                for m in request("/actuator/metrics/" + name, token=token)["measurements"]
            }

        # Apply migrations and create identical data before timing either JVM.
        with container(*common, image) as app:
            ready(app)
            register(0)
            docker(
                "exec",
                db,
                "psql",
                "-U",
                "postgres",
                "-c",
                "update users set role_id=(select id from role where name='ADMIN') "
                "where email='user0@example.test'",
            )
            token = login()["data"]["token"]

        baseline = (
            [before]
            if before
            else [
                "--entrypoint",
                "java",
                image,
                "--add-modules=jdk.jfr",
                "-XX:+UseCompactObjectHeaders",
                "-jar",
                "spring-boot-boilerplate.jar",
            ]
        )
        cached = ["-e", "JAVA_TOOL_OPTIONS=-XX:AOTMode=on", image]
        first = "before" if before else "default CDS"
        second = "after" if before else "Leyden"
        order = [first, second, second, first, first, second]
        if mode is None:
            samples = {first: [], second: []}
            for name in order:
                options = cached if name == second else baseline
                with container(*common, *options) as app:
                    ready(app)
                    samples[name].append(metric("application.ready.time")["VALUE"])
            for name, values in samples.items():
                print(name, values, "median", median(values), "s", flush=True)

        recording = (
            "-XX:StartFlightRecording=settings=profile,dumponexit=true,filename=/tmp/app.jfr"
        )

        actions = {
            "register": register,
            "login": lambda _: login(),
            "users": lambda _: request("/users", token=token),
        }

        def timed(job):
            name, i = job
            epoch = time.time_ns()
            start = time.perf_counter_ns()
            actions[name](i)
            return name, epoch, time.perf_counter_ns() - start

        def profile(app, filename):
            ready(app)
            with ThreadPoolExecutor(max_workers=4) as pool:
                for warmup, jobs, routes in workloads(mode, actions.keys()):
                    list(pool.map(timed, warmup))
                    if mode == "login":
                        cpu_start = metric("process.cpu.time")["COUNT"]
                    start = time.perf_counter()
                    samples = list(pool.map(timed, jobs))
                    elapsed = time.perf_counter() - start
                    for route in routes:
                        report(route, [ns / 1e6 for key, _, ns in samples if key == route], elapsed)
                    if mode == "login":
                        cpu_ns = metric("process.cpu.time")["COUNT"] - cpu_start
                        if cpu_ns <= 0:
                            raise RuntimeError("Process CPU counter did not advance")
                        print(f"JVM CPU: {cpu_ns / len(jobs) / 1e6:.3f} ms/login")
                    if mode == "mixed":
                        with filename.with_suffix(".csv").open("w", newline="") as stream:
                            writer = csv.writer(stream)
                            writer.writerow(["start_epoch_ns", "elapsed_ns"])
                            writer.writerows((ts, ns) for key, ts, ns in samples if key == "login")
            for name in [
                "hikaricp.connections.acquire",
                "hikaricp.connections.pending",
                "hikaricp.connections.active",
                "hikaricp.connections.timeout",
            ]:
                print(name, metric(name))
            print(docker("exec", app, "grep", "VmHWM", "/proc/1/status"))
            docker("stop", app)
            docker("cp", app + ":/tmp/app.jfr", str(filename))
            if not filename.stat().st_size:
                raise RuntimeError("JFR recording is empty")

        prefix = f"{mode}-" if mode else ""
        for i, name in enumerate(order if before else [second]):
            label = f"{name}-{i // 2 + 1}" if before else "benchmark"
            path = Path("build") / f"{prefix}{label}.jfr"
            path.parent.mkdir(exist_ok=True)
            print(path, flush=True)
            flags = "-XX:AOTMode=on " if name == second else ""
            target = image if name == second else before
            with container(*common, "-e", "JAVA_TOOL_OPTIONS=" + flags + recording, target) as app:
                profile(app, path)
            if before and mode != "login":
                # Restore the one-admin fixture in this disposable database.
                docker(
                    "exec",
                    db,
                    "psql",
                    "-U",
                    "postgres",
                    "-c",
                    "delete from users where email <> 'user0@example.test'",
                )


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("image")
    parser.add_argument("before", nargs="?")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument(
        "--warm",
        dest="mode",
        action="store_const",
        const="warm",
        help="Use longer warm-up and measurement periods",
    )
    mode.add_argument(
        "--login-only",
        dest="mode",
        action="store_const",
        const="login",
        help="Measure 1,000 logins and JVM CPU time",
    )
    mode.add_argument(
        "--mixed",
        dest="mode",
        action="store_const",
        const="mixed",
        help="Interleave registration, login and list requests",
    )
    args = parser.parse_args()
    if any(image and image.startswith("-") for image in (args.image, args.before)):
        parser.error("Expected Docker image names")
    benchmark(args.image, args.before, args.mode)
