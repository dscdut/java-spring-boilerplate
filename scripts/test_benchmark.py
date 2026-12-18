import io
import unittest
from collections import Counter
from contextlib import redirect_stdout

from benchmark import mixed_requests, report, workloads


class BenchmarkTest(unittest.TestCase):
    def test_mixed_schedule(self):
        routes = ["register", "login", "users"]
        [(warmup, jobs, measured)] = workloads("mixed", routes)
        self.assertEqual(measured, routes)
        self.assertEqual(jobs, mixed_requests(200, offset=20))
        self.assertEqual(
            Counter(name for name, _ in jobs), {"register": 200, "login": 1000, "users": 2000}
        )
        ids = [i for name, i in warmup + jobs if name == "register"]
        self.assertEqual(ids, list(range(1, 221)))
        for start in range(0, len(jobs), 16):
            self.assertEqual(
                Counter(name for name, _ in jobs[start : start + 16]),
                {"register": 1, "login": 5, "users": 10},
            )

    def test_login_percentiles_and_rate_use_the_entire_window(self):
        with redirect_stdout(io.StringIO()) as output:
            report("login", list(range(1000, 0, -1)), 25)
        self.assertEqual(
            output.getvalue().strip(),
            "login: 40.0 req/s, p50 500.0 ms, p95 950.0 ms, p99 990.0 ms",
        )
