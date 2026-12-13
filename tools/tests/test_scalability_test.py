import argparse
import unittest

from tools.scalability_test import evaluate, parse_replicas, stable_throughput


def result(replicas, stable_rate, useful=None, lost=0, members=None):
    useful = useful or min(replicas, 3)
    return {"replicas": replicas, "useful_consumers": useful, "messages": 1000, "received": 1000 - lost,
            "lost": lost, "duplicates": 0, "stable_rate": stable_rate,
            "max_members_with_partitions": useful if members is None else members, "assignment": {}}


def check(checks, fragment):
    return next(passed for name, passed, _ in checks if fragment in name)


class StableThroughputTest(unittest.TestCase):
    def test_ignores_partial_edges_and_seconds_before_the_group_is_complete(self):
        per_second = {5: 50, 6: 100, 7: 300, 8: 300, 9: 120}
        members = {5: 1, 6: 1, 7: 3, 8: 3, 9: 3}

        rate, seconds = stable_throughput(per_second, members, useful_consumers=3)

        self.assertEqual((300, 2), (rate, seconds))

    def test_no_stable_window(self):
        self.assertEqual((None, 0), stable_throughput({1: 10, 2: 10}, {1: 1, 2: 1}, 1))
        self.assertEqual((None, 0), stable_throughput({1: 10, 2: 10, 3: 10}, {2: 1}, 2))


class ScalabilityEvaluationTest(unittest.TestCase):
    def test_throughput_that_scales_passes(self):
        checks = evaluate([result(1, 400), result(2, 780), result(3, 1150)], min_speedup=1.5)

        self.assertTrue(all(passed for _, passed, _ in checks))

    def test_flat_throughput_fails_rnf16(self):
        checks = evaluate([result(1, 400), result(3, 420)], min_speedup=1.5)

        self.assertFalse(check(checks, "RNF16"))

    def test_extra_replicas_beyond_partitions_do_not_count_as_more_consumers(self):
        checks = evaluate([result(1, 400), result(3, 1100), result(4, 1100, useful=3)], min_speedup=1.5)

        self.assertTrue(check(checks, "RNF16"))

    def test_loss_and_missing_consumers_fail(self):
        checks = evaluate([result(1, 400, lost=2), result(2, 800, members=1)], min_speedup=1.5)

        self.assertFalse(check(checks, "1 réplica(s): fila escoada"))
        self.assertFalse(check(checks, "2 réplica(s): 2 consumidor"))

    def test_single_measurement_cannot_prove_scaling(self):
        self.assertFalse(check(evaluate([result(1, 400)], 1.5), "RNF16"))

    def test_replicas_parsing(self):
        self.assertEqual([1, 2, 3], parse_replicas("3,1,2,2"))
        with self.assertRaises(argparse.ArgumentTypeError):
            parse_replicas("0,1")


if __name__ == "__main__":
    unittest.main()
