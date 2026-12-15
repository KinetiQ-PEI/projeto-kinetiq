"""Verifica falsos positivos do smoke test sem precisar de Docker."""

import json
from pathlib import Path
import sys
import time
from types import SimpleNamespace
import unittest
from unittest.mock import patch

from tools import smoke_test_pipeline as smoke


class Message:
    def __init__(self, topic, key, event_id, headers=None):
        self._topic = topic
        self._key = key
        self._value = json.dumps({"eventId": event_id}).encode()
        self._headers = headers

    def error(self):
        return None

    def topic(self):
        return self._topic

    def key(self):
        return self._key

    def value(self):
        return self._value

    def headers(self):
        return self._headers

    def partition(self):
        return 0

    def offset(self):
        return 0


class SmokeTestChecks(unittest.TestCase):
    def test_batch_checks_every_processed_id_and_rejects_duplicates(self):
        class Consumer:
            def __init__(self, messages):
                self.messages = iter(messages)

            def poll(self, timeout):
                return next(self.messages, None)

        topic = "kinetiq/bikes/MB-2026-999/telemetry"
        valid_a = Message(smoke.PROCESSED_TOPIC, b"MB-2026-999", "a")
        valid_b = Message(smoke.PROCESSED_TOPIC, b"MB-2026-999", "b")
        invalid = Message(smoke.DLQ_TOPIC, topic.encode(), "bad",
                          [(smoke.REJECTION_REASON_HEADER, b"SCHEMA_VIOLATION")])
        args = ({"a", "b"}, "bad", "MB-2026-999", topic, time.monotonic() + 1)
        report = smoke.wait_for_results(Consumer([valid_a, valid_b, invalid]), *args, settle_seconds=0)
        self.assertEqual(report["valid_processed"], 2)
        with self.assertRaisesRegex(RuntimeError, "duplicados"):
            smoke.wait_for_results(Consumer([valid_a, valid_a, valid_b, invalid]), *args, settle_seconds=0)

    def test_reads_only_offsets_after_the_initial_high_watermarks(self):
        class TopicPartition:
            def __init__(self, topic, partition, offset=None):
                self.topic, self.partition, self.offset = topic, partition, offset

        class Consumer:
            def list_topics(self, timeout):
                return SimpleNamespace(topics={
                    name: SimpleNamespace(error=None, partitions={0: None, 1: None})
                    for name in (smoke.PROCESSED_TOPIC, smoke.DLQ_TOPIC)
                })

            def get_watermark_offsets(self, partition, timeout, cached):
                return 0, 40 + partition.partition

            def assign(self, partitions):
                self.assigned = partitions

            def close(self):
                pass

        consumer = Consumer()
        kafka = SimpleNamespace(Consumer=lambda config: consumer, TopicPartition=TopicPartition)
        with patch.dict(sys.modules, {"confluent_kafka": kafka}):
            self.assertIs(smoke.consumer_from_current_end("localhost:9092", 2), consumer)
        self.assertEqual([p.offset for p in consumer.assigned], [40, 41, 40, 41])

    def test_requires_every_connector_task_running(self):
        responses = {
            "http://connect/connectors": ["mqtt", "influx"],
            "http://connect/connectors/mqtt/status": {
                "connector": {"state": "RUNNING"},
                "tasks": [{"id": 0, "state": "RUNNING"}],
            },
            "http://connect/connectors/influx/status": {
                "connector": {"state": "RUNNING"},
                "tasks": [{"id": 0, "state": "FAILED"}],
            },
        }
        with patch.object(smoke, "get_json", side_effect=lambda url, timeout: responses[url]):
            with self.assertRaisesRegex(RuntimeError, "FAILED"):
                smoke.check_connector_tasks("http://connect", 1)
            responses["http://connect/connectors/influx/status"]["tasks"][0]["state"] = "RUNNING"
            self.assertEqual(smoke.check_connector_tasks("http://connect", 1), (2, 2))

    def test_correlates_events_and_requires_dlq_reason(self):
        valid = Message(smoke.PROCESSED_TOPIC, b"MB-2026-999", "valid-id")
        invalid = Message(smoke.DLQ_TOPIC, b"kinetiq/bikes/MB-2026-999/telemetry", "invalid-id",
                          [(smoke.REJECTION_REASON_HEADER, b"SCHEMA_VIOLATION")])
        classify = lambda message: smoke.classify_record(
            message, "valid-id", "invalid-id", "MB-2026-999", "kinetiq/bikes/MB-2026-999/telemetry"
        )
        self.assertEqual(classify(valid), "valid")
        self.assertEqual(classify(invalid), "invalid")
        self.assertIsNone(classify(Message(smoke.PROCESSED_TOPIC, b"MB-2026-999", "old-id")))
        unrelated = Message(smoke.PROCESSED_TOPIC, b"MB-2026-999", "old-id")
        unrelated._value = b"[]"
        self.assertIsNone(classify(unrelated))
        invalid._headers = None
        with self.assertRaisesRegex(RuntimeError, "SCHEMA_VIOLATION"):
            classify(invalid)
        with self.assertRaisesRegex(RuntimeError, "tópico/chave errados"):
            classify(Message(smoke.DLQ_TOPIC, b"MB-2026-999", "valid-id"))

    def test_generated_payloads_follow_the_shared_schema(self):
        from jsonschema import Draft7Validator, FormatChecker

        schema = json.loads(Path(smoke.SCHEMA_PATH).read_text(encoding="utf-8"))
        validator = Draft7Validator(schema, format_checker=FormatChecker())
        valid, invalid = smoke.make_events("MB-2026-999")
        self.assertFalse(list(validator.iter_errors(valid)))
        self.assertTrue(list(validator.iter_errors(invalid)))
        self.assertNotEqual(valid["eventId"], invalid["eventId"])


if __name__ == "__main__":
    unittest.main()
