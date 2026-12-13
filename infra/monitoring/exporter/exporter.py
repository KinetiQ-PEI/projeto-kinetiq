"""Internal Prometheus exporter for Kafka Connect tasks, consumer lag and brokers."""

import json
import os
import socket
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import quote
from urllib.request import urlopen

from confluent_kafka import Consumer, TopicPartition


CONNECT_URL = os.getenv("CONNECT_URL", "http://kafka-connect:8083").rstrip("/")
KAFKA_BOOTSTRAP = os.getenv("KAFKA_BOOTSTRAP", "kafka:29092")
MQTT_HOST = os.getenv("MQTT_HOST", "mosquitto")
HEALTH_TARGETS = {
    "fleet-management": "http://fleet-management:9091/actuator/health/readiness",
    "telemetry-processing": "http://telemetry-processing:9091/actuator/health/readiness",
}
GROUP_TOPICS = os.getenv(
    "GROUP_TOPICS",
    "telemetry-processing:telemetry.device.raw,"
    "fleet-management-bike-positions:telemetry.device.processed,"
    "connect-influxdb-sink-telemetry:telemetry.device.processed",
)


def sample(name, value, **labels):
    suffix = ""
    if labels:
        parts = [f'{key}={json.dumps(str(val))}' for key, val in sorted(labels.items())]
        suffix = "{" + ",".join(parts) + "}"
    return f"{name}{suffix} {value}\n"


def connect_metrics():
    lines = []
    with urlopen(f"{CONNECT_URL}/connectors", timeout=4) as response:
        names = json.load(response)
    for name in names:
        with urlopen(f"{CONNECT_URL}/connectors/{quote(name, safe='')}/status", timeout=4) as response:
            status = json.load(response)
        lines.append(sample("kinetiq_connect_connector_running", int(status["connector"]["state"] == "RUNNING"), connector=name))
        tasks = status.get("tasks", [])
        lines.append(sample("kinetiq_connect_tasks_total", len(tasks), connector=name))
        for task in tasks:
            lines.append(sample("kinetiq_connect_task_running", int(task["state"] == "RUNNING"),
                                connector=name, task=task["id"]))
    lines.append(sample("kinetiq_connect_connectors_total", len(names)))
    return lines


def kafka_metrics():
    lines = []
    for item in GROUP_TOPICS.split(","):
        group, topic = item.strip().split(":", 1)
        consumer = Consumer({"bootstrap.servers": KAFKA_BOOTSTRAP, "group.id": group,
                             "enable.auto.commit": False, "socket.timeout.ms": 4000})
        try:
            metadata = consumer.list_topics(topic, timeout=4)
            if topic not in metadata.topics or metadata.topics[topic].error:
                raise RuntimeError(f"Kafka topic unavailable: {topic}")
            partitions = [TopicPartition(topic, p) for p in metadata.topics[topic].partitions]
            if not partitions:
                raise RuntimeError(f"Kafka topic has no partitions: {topic}")
            committed = consumer.committed(partitions, timeout=4)
            lag = 0
            known = 1
            for partition in committed:
                if partition.offset < 0:
                    known = 0
                    continue
                _, high = consumer.get_watermark_offsets(partition, timeout=4, cached=False)
                lag += max(0, high - partition.offset)
            lines.append(sample("kinetiq_kafka_consumer_lag", lag, group=group, topic=topic))
            lines.append(sample("kinetiq_kafka_consumer_offsets_known", known, group=group, topic=topic))
        finally:
            consumer.close()
    lines.append(sample("kinetiq_kafka_broker_up", 1))
    return lines


def mqtt_metrics():
    try:
        with socket.create_connection((MQTT_HOST, 1883), timeout=4):
            return [sample("kinetiq_mqtt_broker_up", 1)]
    except OSError:
        return [sample("kinetiq_mqtt_broker_up", 0)]


def health_metrics():
    lines = []
    for service, url in HEALTH_TARGETS.items():
        try:
            with urlopen(url, timeout=4) as response:
                healthy = response.status == 200 and json.load(response).get("status") == "UP"
        except (OSError, ValueError):
            healthy = False
        lines.append(sample("kinetiq_service_healthy", int(healthy), service=service))
    return lines


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/metrics":
            self.send_error(404)
            return
        try:
            body = "".join(connect_metrics() + kafka_metrics() + mqtt_metrics() + health_metrics()).encode()
            self.send_response(200)
        except Exception as error:
            body = (sample("kinetiq_exporter_scrape_error", 1) + f"# {type(error).__name__}\n").encode()
            self.send_response(503)
        self.send_header("Content-Type", "text/plain; version=0.0.4; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 9108), Handler).serve_forever()
