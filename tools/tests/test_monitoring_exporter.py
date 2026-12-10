import importlib.util
from pathlib import Path
import sys
from types import SimpleNamespace
import unittest
from unittest.mock import patch


class Partition:
    def __init__(self, topic, partition, offset=-1):
        self.topic, self.partition, self.offset = topic, partition, offset


class Consumer:
    def __init__(self, config):
        self.group = config["group.id"]

    def list_topics(self, topic, timeout):
        return SimpleNamespace(topics={topic: SimpleNamespace(error=None, partitions={0: None})})

    def committed(self, partitions, timeout):
        return [Partition(partitions[0].topic, 0, 7)]

    def get_watermark_offsets(self, partition, timeout, cached):
        return 0, 12

    def close(self):
        pass


class MonitoringExporterTest(unittest.TestCase):
    def test_consumer_lag_uses_committed_and_high_offsets(self):
        fake = SimpleNamespace(Consumer=Consumer, TopicPartition=Partition)
        module_path = Path(__file__).resolve().parents[2] / "infra/monitoring/exporter/exporter.py"
        spec = importlib.util.spec_from_file_location("kiq47_exporter_test", module_path)
        module = importlib.util.module_from_spec(spec)
        with patch.dict(sys.modules, {"confluent_kafka": fake}):
            spec.loader.exec_module(module)
        with patch.object(module, "GROUP_TOPICS", "test-group:telemetry.device.raw"):
            lines = module.kafka_metrics()
        self.assertIn('kinetiq_kafka_consumer_lag{group="test-group",topic="telemetry.device.raw"} 5\n', lines)
        self.assertEqual(lines.count("kinetiq_kafka_broker_up 1\n"), 1)


if __name__ == "__main__":
    unittest.main()
