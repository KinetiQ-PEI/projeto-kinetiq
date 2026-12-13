import argparse
import json
from pathlib import Path
import random
import unittest

from jsonschema import Draft7Validator, FormatChecker

from tools.stress_test_pipeline import (StepResult, Timestamps, bike_id, latency_timeline, make_event,
                                        parse_flux_count, parse_rates, summarize)

SCHEMA = json.loads((Path(__file__).resolve().parents[2] / "docs" / "schemas" / "telemetry-schema.json")
                    .read_text(encoding="utf-8"))


def step_with(rate=500, duration=10.0, published=5000, acked=None):
    ids = [f"e{i}" for i in range(published)]
    return StepResult(rate=rate, duration_s=duration, published=ids,
                      acked=set(ids if acked is None else ids[:acked]))


def check(checks, prefix):
    return next(passed for name, passed, _ in checks if name.startswith(prefix))


class StressPayloadTest(unittest.TestCase):
    def test_events_match_the_telemetry_schema(self):
        validator = Draft7Validator(SCHEMA, format_checker=FormatChecker())
        rng = random.Random(1)
        for index in (1, 42, 999):
            event = make_event(bike_id(9123, index), 1_700_000_000_000, rng)
            self.assertEqual([], [e.message for e in validator.iter_errors(event)])

    def test_timestamps_are_strictly_increasing_per_bike(self):
        stamps = Timestamps()
        self.assertEqual([1000, 1001, 1002], [stamps.next("MB-9000-001", 1000) for _ in range(3)])
        self.assertEqual(1000, stamps.next("MB-9000-002", 1000))
        self.assertEqual(5000, stamps.next("MB-9000-001", 5000))


class StressSummaryTest(unittest.TestCase):
    def test_step_passes_without_loss_and_with_low_latency(self):
        step = step_with()
        seen = {event_id: (20 + i % 50, 1000 + i * 2) for i, event_id in enumerate(step.published)}

        summary, checks = summarize(step, seen, max_latency_ms=500)

        self.assertTrue(summary["passed"])
        self.assertEqual(0, summary["lost"])
        self.assertAlmostEqual(500, summary["processed_rate"], delta=1)

    def test_lost_messages_fail_the_step(self):
        step = step_with()
        seen = {event_id: (10, 1000 + i) for i, event_id in enumerate(step.published[:-3])}

        summary, checks = summarize(step, seen, max_latency_ms=500)

        self.assertEqual(3, summary["lost"])
        self.assertFalse(check(checks, "Sem perdas"))
        self.assertFalse(summary["passed"])

    def test_high_p95_latency_fails_the_step(self):
        step = step_with(published=100)
        seen = {event_id: (900 if i >= 90 else 50, 1000 + i) for i, event_id in enumerate(step.published)}

        _, checks = summarize(step, seen, max_latency_ms=500)

        self.assertFalse(check(checks, "Latência p95"))

    def test_generator_below_target_rate_fails_the_step(self):
        step = step_with(rate=1000, duration=10.0, published=5000)
        seen = {event_id: (10, 1000 + i) for i, event_id in enumerate(step.published)}

        _, checks = summarize(step, seen, max_latency_ms=500)

        self.assertFalse(check(checks, "Gerador atingiu"))

    def test_missing_influx_points_fail_the_step(self):
        step = step_with(published=10)
        step.persisted_points, step.persisted_expected = 8, 10
        seen = {event_id: (10, 1000 + i) for i, event_id in enumerate(step.published)}

        summary, checks = summarize(step, seen, max_latency_ms=500)

        self.assertFalse(check(checks, "InfluxDB"))
        self.assertFalse(summary["passed"])


class LatencyTimelineTest(unittest.TestCase):
    def test_isolated_spike_shows_in_its_own_window(self):
        # 30 s a 10 msg/s; entre os 10 e os 20 s a latência sobe para 2000 ms
        received = []
        for i in range(300):
            published = 1_000_000 + i * 100
            latency = 2000 if 10_000 <= i * 100 < 20_000 else 10
            received.append((latency, published + latency))

        self.assertEqual([10, 2000, 10], latency_timeline(received))
        self.assertEqual([], latency_timeline([]))


class StressParsingTest(unittest.TestCase):
    def test_flux_count_csv(self):
        body = ",result,table,_value\r\n,_result,0,1234\r\n\r\n"
        self.assertEqual(1234, parse_flux_count(body))
        self.assertEqual(0, parse_flux_count("\r\n"))

    def test_rates(self):
        self.assertEqual([250, 500], parse_rates("250, 500"))
        with self.assertRaises(argparse.ArgumentTypeError):
            parse_rates("0,500")


if __name__ == "__main__":
    unittest.main()
