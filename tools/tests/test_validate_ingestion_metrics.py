import unittest

from tools.validate_ingestion import Report, evaluate


class IngestionMetricsTest(unittest.TestCase):
    def test_duplicate_and_loss_thresholds_are_enforced(self):
        report = Report()
        report.per_bike["MB-2026-001"] = [1000]
        report.latencies_ms = [20]
        report.duplicates = 1

        checks = evaluate(report, interval=1, max_latency_ms=100,
                          min_bikes=1, expected_per_bike=2)

        self.assertFalse(next(passed for name, passed, _ in checks if name.startswith("Sem perdas")))
        self.assertFalse(next(passed for name, passed, _ in checks if name.startswith("Duplicados")))


if __name__ == "__main__":
    unittest.main()
