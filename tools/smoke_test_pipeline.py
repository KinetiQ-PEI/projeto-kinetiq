#!/usr/bin/env python3
# /// script
# requires-python = ">=3.10"
# dependencies = ["confluent-kafka==2.16.2", "jsonschema==4.26.0", "paho-mqtt==2.1.0"]
# ///
"""Smoke test finito: Kafka Connect, MQTT -> processed e rejeição -> DLQ.

Requer o Compose com os perfis app ativos. Corre no host, sem alterar conectores.
Publica dois eventos com IDs únicos e termina com código 1 se faltar qualquer etapa.
"""

import argparse
import json
import os
from pathlib import Path
import sys
import threading
import time
from urllib.error import HTTPError, URLError
from urllib.parse import quote
from urllib.request import urlopen
from uuid import uuid4


PROCESSED_TOPIC = "telemetry.device.processed"
DLQ_TOPIC = "telemetry.device.dlq"
REJECTION_REASON_HEADER = "x-rejection-reason"
SCHEMA_PATH = Path(__file__).resolve().parent.parent / "docs" / "schemas" / "telemetry-schema.json"


def get_json(url, timeout):
    try:
        with urlopen(url, timeout=timeout) as response:
            return json.load(response)
    except (HTTPError, URLError, TimeoutError, ValueError) as error:
        raise RuntimeError(f"Kafka Connect indisponível em {url}: {error}") from error


def check_connector_tasks(connect_url, timeout):
    """Exige conector e todas as suas tasks em RUNNING, não só REST disponível."""
    base = connect_url.rstrip("/")
    names = get_json(f"{base}/connectors", timeout)
    if not isinstance(names, list) or not names:
        raise RuntimeError("Kafka Connect não tem conectores registados")
    total = 0
    for name in names:
        status = get_json(f"{base}/connectors/{quote(name, safe='')}/status", timeout)
        connector_state = status.get("connector", {}).get("state")
        tasks = status.get("tasks", [])
        if connector_state != "RUNNING" or not tasks:
            raise RuntimeError(f"Conector {name}: estado={connector_state}, tasks={tasks}")
        stopped = [task for task in tasks if task.get("state") != "RUNNING"]
        if stopped:
            raise RuntimeError(f"Conector {name}: tasks fora de RUNNING: {stopped}")
        total += len(tasks)
    return len(names), total


def wait_for_connectors(connect_url, deadline):
    last_error = None
    while time.monotonic() < deadline:
        try:
            return check_connector_tasks(connect_url, min(5, max(0.1, deadline - time.monotonic())))
        except RuntimeError as error:
            last_error = error
            time.sleep(min(2, max(0, deadline - time.monotonic())))
    raise RuntimeError(f"Kafka Connect não ficou pronto: {last_error}")


def consumer_from_current_end(bootstrap, timeout):
    """Fixa o high watermark de cada partição antes da publicação MQTT."""
    from confluent_kafka import Consumer, TopicPartition

    consumer = Consumer({
        "bootstrap.servers": bootstrap,
        "group.id": f"kiq47-smoke-{uuid4().hex}",
        "enable.auto.commit": False,
        "auto.offset.reset": "latest",
    })
    try:
        request_timeout = min(timeout, 10)
        metadata = consumer.list_topics(timeout=request_timeout)
        partitions = []
        for topic_name in (PROCESSED_TOPIC, DLQ_TOPIC):
            topic = metadata.topics.get(topic_name)
            if topic is None or topic.error or not topic.partitions:
                raise RuntimeError(f"Tópico Kafka indisponível: {topic_name}")
            for partition_id in topic.partitions:
                _, high = consumer.get_watermark_offsets(
                    TopicPartition(topic_name, partition_id), timeout=request_timeout, cached=False
                )
                partitions.append(TopicPartition(topic_name, partition_id, high))
        consumer.assign(partitions)
        return consumer
    except Exception as error:
        consumer.close()
        raise RuntimeError(f"Falha ao preparar leitor Kafka: {error}") from error


def publish_messages(host, port, username, password, topic, payloads, timeout):
    import paho.mqtt.client as mqtt

    connected = threading.Event()
    result = {}
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2,
                         client_id=f"kiq47-smoke-{uuid4().hex[:12]}")
    client.connect_timeout = timeout
    if username:
        client.username_pw_set(username, password)

    def on_connect(client, userdata, flags, reason_code, properties):
        result["reason"] = reason_code
        connected.set()

    client.on_connect = on_connect
    client.connect_async(host, port, keepalive=30)
    client.loop_start()
    try:
        if not connected.wait(timeout):
            raise TimeoutError(f"MQTT não ligou a {host}:{port} em {timeout:g}s")
        if result["reason"].is_failure:
            raise RuntimeError(f"MQTT recusou a ligação: {result['reason']}")
        for payload in payloads:
            info = client.publish(topic, json.dumps(payload, separators=(",", ":")), qos=1, retain=False)
            if info.rc != mqtt.MQTT_ERR_SUCCESS:
                raise RuntimeError(f"MQTT recusou a publicação: {info.rc}")
            info.wait_for_publish(timeout=timeout)
            if not info.is_published():
                raise TimeoutError(f"MQTT não confirmou o evento {payload['eventId']}")
    finally:
        client.disconnect()
        client.loop_stop()


def classify_record(message, valid_id, invalid_id, bike_id, mqtt_topic):
    """Devolve 'valid'/'invalid' para os dois eventos desta execução, ou None."""
    if message.error():
        raise RuntimeError(f"Erro ao ler Kafka: {message.error()}")
    try:
        event = json.loads(message.value())
    except (TypeError, ValueError, UnicodeDecodeError):
        return None
    if not isinstance(event, dict):
        return None
    event_id = event.get("eventId")
    if event_id not in (valid_id, invalid_id):
        return None
    if event_id == valid_id:
        if message.topic() != PROCESSED_TOPIC or message.key() != bike_id.encode():
            raise RuntimeError(f"Evento válido no tópico/chave errados: {message.topic()}")
        return "valid"
    if message.topic() != DLQ_TOPIC or message.key() != mqtt_topic.encode():
        raise RuntimeError(f"Evento inválido no tópico/chave errados: {message.topic()}")
    headers = dict(message.headers() or [])
    reason = headers.get(REJECTION_REASON_HEADER)
    if reason != b"SCHEMA_VIOLATION":
        raise RuntimeError(f"DLQ sem motivo SCHEMA_VIOLATION: {reason!r}")
    return "invalid"


def wait_for_results(consumer, valid_id, invalid_id, bike_id, mqtt_topic, deadline):
    seen = set()
    while time.monotonic() < deadline and seen != {"valid", "invalid"}:
        try:
            message = consumer.poll(min(1, max(0, deadline - time.monotonic())))
        except Exception as error:
            raise RuntimeError(f"Falha ao consumir Kafka: {error}") from error
        if message is not None:
            match = classify_record(message, valid_id, invalid_id, bike_id, mqtt_topic)
            if match is not None:
                seen.add(match)
                print(f"[OK] {match}: {message.topic()} partition={message.partition()} offset={message.offset()}")
    missing = {"valid", "invalid"} - seen
    if missing:
        raise RuntimeError(f"Timeout à espera de {', '.join(sorted(missing))}")


def make_events(bike_id):
    event = {
        "schemaVersion": "1.0",
        "eventId": str(uuid4()),
        "bikeId": bike_id,
        "deviceId": "kiq47-smoke-test",
        "timestamp": time.time_ns() // 1_000_000,
        "location": {"latitude": 40.6405, "longitude": -8.6538},
        "metrics": {"speed": 18.5, "batteryLevel": 77, "odometer": 0.0},
        "status": "IN_USE",
    }
    invalid = json.loads(json.dumps(event))
    invalid["eventId"] = str(uuid4())
    invalid["metrics"]["batteryLevel"] = 150
    return event, invalid


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--connect-url", default="http://localhost:8083")
    parser.add_argument("--kafka-bootstrap", default="localhost:9092")
    parser.add_argument("--mqtt-host", default="localhost")
    parser.add_argument("--mqtt-port", type=int, default=1883)
    parser.add_argument("--mqtt-username", default=os.getenv("MQTT_USERNAME"))
    parser.add_argument("--mqtt-password", default=os.getenv("MQTT_PASSWORD"))
    parser.add_argument("--bike-id", default="MB-2026-999")
    parser.add_argument("--ready-timeout", type=float, default=60)
    parser.add_argument("--message-timeout", type=float, default=60)
    args = parser.parse_args()
    if not (1 <= args.mqtt_port <= 65535) or args.ready_timeout <= 0 or args.message_timeout <= 0:
        parser.error("porta e timeouts devem ser positivos")
    if args.mqtt_password and not args.mqtt_username:
        parser.error("--mqtt-password requer --mqtt-username")

    from jsonschema import Draft7Validator, FormatChecker

    schema = json.loads(SCHEMA_PATH.read_text(encoding="utf-8"))
    validator = Draft7Validator(schema, format_checker=FormatChecker())
    valid, invalid = make_events(args.bike_id)
    if not validator.is_valid(valid) or validator.is_valid(invalid):
        parser.error("bike ID inválido ou payloads não correspondem ao schema de telemetria")
    mqtt_topic = f"kinetiq/bikes/{args.bike_id}/telemetry"

    consumer = None
    try:
        connectors, tasks = wait_for_connectors(
            args.connect_url, time.monotonic() + args.ready_timeout
        )
        print(f"[OK] Kafka Connect: {connectors} conectores, {tasks} tasks RUNNING")
        consumer = consumer_from_current_end(args.kafka_bootstrap, args.ready_timeout)
        publish_messages(args.mqtt_host, args.mqtt_port, args.mqtt_username,
                         args.mqtt_password, mqtt_topic, (valid, invalid), args.ready_timeout)
        wait_for_results(consumer, valid["eventId"], invalid["eventId"],
                         args.bike_id, mqtt_topic, time.monotonic() + args.message_timeout)
        connectors, tasks = check_connector_tasks(args.connect_url, min(5, args.ready_timeout))
        print(f"[OK] Kafka Connect após publicação: {connectors} conectores, {tasks} tasks RUNNING")
        return 0
    except (OSError, RuntimeError, TimeoutError) as error:
        print(f"[FALHA] {error}", file=sys.stderr)
        return 1
    finally:
        if consumer is not None:
            consumer.close()


if __name__ == "__main__":
    raise SystemExit(main())
