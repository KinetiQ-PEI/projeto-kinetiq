#!/usr/bin/env python3
# /// script
# requires-python = ">=3.10"
# dependencies = ["confluent-kafka==2.16.2", "paho-mqtt==2.1.0"]
# ///
"""Teste de stress do pipeline de telemetria (KIQ-54): RNF14 e RNF15.

Publica telemetria sintética no Mosquitto por patamares de cadência crescente (ex.: 250, 500, 750,
1000 msg/s) e, em cada patamar, mede de ponta a ponta:

- perdas: eventos confirmados pelo broker (PUBACK) que não chegaram a telemetry.device.processed;
- latência MQTT -> processed = timestamp do registo no processed (escrito pelo Telemetry Processing)
  - timestamp do payload (hora da publicação). O gerador e o Kafka correm na mesma máquina;
- cadência real do gerador e do processamento;
- persistência: pontos no InfluxDB para as bicicletas do teste e quanto tempo depois do fim do patamar
  o InfluxDB fica completo (o sink escreve em lotes, por isso é medido por amostragem).

Um patamar passa se não houver perdas, se o p95 da latência ficar abaixo de --max-latency-ms e se o
gerador tiver conseguido manter a cadência pedida. O primeiro patamar que falha é o ponto de rutura;
por omissão o teste para aí (--keep-going continua).

Cada execução usa IDs MB-9XXX-NNN (ano 9000-9999 ao acaso), para não se misturar com a frota real
nem com execuções anteriores. A fleet-management descarta as posições destas bicicletas por não
estarem registadas (métrica kinetiq.fleet.position.discarded).

Uso (com a infraestrutura e o perfil app a correr, ver docs/scalability.md):
    uv run tools/stress_test_pipeline.py
    uv run tools/stress_test_pipeline.py --rates 500 --step-seconds 120
    uv run tools/stress_test_pipeline.py --rates 250,500,1000,1500,2000 --keep-going
Sem uv: python3 -m pip install -r tools/requirements.txt && python3 tools/stress_test_pipeline.py ...
"""

import argparse
import csv
from dataclasses import dataclass, field
import io
import json
import os
from pathlib import Path
import random
import sys
import threading
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
from uuid import uuid4

PROCESSED_TOPIC = "telemetry.device.processed"
TOPIC_TEMPLATE = "kinetiq/bikes/{bike_id}/telemetry"
DEFAULT_RATES = "250,500,750,1000"
DEFAULT_STEP_SECONDS = 60.0
DEFAULT_WARMUP_SECONDS = 15.0
DEFAULT_BIKES = 500
DEFAULT_MAX_LATENCY_MS = 500.0  # RNF14
TARGET_RATE_TOLERANCE = 0.95  # o gerador tem de atingir 95% da cadência pedida
DEFAULT_DRAIN_TIMEOUT = 30.0
DEFAULT_PERSIST_TIMEOUT = 60.0
TICK_SECONDS = 0.005
INFLUX_POLL_SECONDS = 0.5
MAX_INFLIGHT = 1000
AVEIRO = (40.6405, -8.6538)


def percentile(values, p):
    ordered = sorted(values)
    index = min(len(ordered) - 1, max(0, round(p / 100 * (len(ordered) - 1))))
    return ordered[index]


def bike_id(run_year, index):
    return f"MB-{run_year:04d}-{index:03d}"


def make_event(bike, timestamp_ms, rng):
    """Payload conforme docs/schemas/telemetry-schema.json, sem valores que gerem alertas da frota."""
    return {
        "schemaVersion": "1.0",
        "eventId": str(uuid4()),
        "bikeId": bike,
        "deviceId": "kiq54-stress-test",
        "timestamp": timestamp_ms,
        "location": {"latitude": round(AVEIRO[0] + rng.uniform(-0.01, 0.01), 6),
                     "longitude": round(AVEIRO[1] + rng.uniform(-0.01, 0.01), 6)},
        "metrics": {"speed": round(rng.uniform(10, 25), 1), "batteryLevel": rng.randint(60, 100),
                    "odometer": round(rng.uniform(0, 500), 2)},
        "status": "IN_USE",
    }


class Timestamps:
    """Timestamps em ms estritamente crescentes por bicicleta: no InfluxDB, dois pontos da mesma
    bicicleta com o mesmo instante seriam um só (o segundo substitui o primeiro)."""

    def __init__(self):
        self._last = {}

    def next(self, bike, now_ms):
        value = max(now_ms, self._last.get(bike, -1) + 1)
        self._last[bike] = value
        return value


@dataclass
class StepResult:
    rate: int
    duration_s: float
    published: list = field(default_factory=list)  # eventIds publicados
    acked: set = field(default_factory=set)  # eventIds confirmados pelo broker (PUBACK)
    persisted_after_s: float | None = None  # InfluxDB completo N s após o fim do patamar
    persisted_points: int | None = None
    persisted_expected: int | None = None


def latency_timeline(received, window_ms=10_000):
    """p95 da latência por janelas de window_ms, pela hora de publicação. Mostra se a latência alta
    é constante (o pipeline não aguenta) ou um pico isolado (pausa de GC, rebalanceamento, arranque).
    received: lista de (latência ms, timestamp do registo no processed)."""
    if not received:
        return []
    published = [(stamp - latency, latency) for latency, stamp in received]
    start = min(p for p, _ in published)
    windows = {}
    for p, latency in published:
        windows.setdefault(int((p - start) // window_ms), []).append(latency)
    return [percentile(windows[w], 95) if w in windows else None for w in range(max(windows) + 1)]


def summarize(step, seen, max_latency_ms):
    """Resume um patamar. seen: eventId -> (latência ms, timestamp do registo no processed).
    Não depende do MQTT nem do Kafka (testável à parte)."""
    received = [seen[event_id] for event_id in step.acked if event_id in seen]
    latencies = [latency for latency, _ in received]
    stamps = [stamp for _, stamp in received]
    lost = len(step.acked) - len(received)
    publish_rate = len(step.published) / step.duration_s if step.duration_s > 0 else 0.0
    window_s = (max(stamps) - min(stamps)) / 1000 if len(stamps) > 1 else 0.0
    processed_rate = (len(stamps) - 1) / window_s if window_s > 0 else 0.0
    summary = {
        "target_rate": step.rate,
        "duration_s": round(step.duration_s, 2),
        "published": len(step.published),
        "acked": len(step.acked),
        "unacked": len(step.published) - len(step.acked),
        "received": len(received),
        "lost": lost,
        "loss_rate": lost / len(step.acked) if step.acked else None,
        "publish_rate": round(publish_rate, 1),
        "processed_rate": round(processed_rate, 1),
        "latency_p50_ms": percentile(latencies, 50) if latencies else None,
        "latency_p95_ms": percentile(latencies, 95) if latencies else None,
        "latency_p99_ms": percentile(latencies, 99) if latencies else None,
        "latency_max_ms": max(latencies) if latencies else None,
        "latency_p95_per_10s": latency_timeline(received),
        "persisted_points": step.persisted_points,
        "persisted_expected": step.persisted_expected,
        "persisted_after_s": step.persisted_after_s,
    }
    checks = [
        (f"Gerador atingiu {TARGET_RATE_TOLERANCE:.0%} de {step.rate} msg/s",
         publish_rate >= step.rate * TARGET_RATE_TOLERANCE, f"{publish_rate:.0f} msg/s"),
        ("Todas as publicações confirmadas pelo broker", summary["unacked"] == 0,
         f"{summary['unacked']} sem PUBACK"),
        ("Sem perdas MQTT -> processed (RNF15)", bool(step.acked) and lost == 0,
         f"{len(received)}/{len(step.acked)}"),
        (f"Latência p95 < {max_latency_ms:g} ms (RNF14)",
         bool(latencies) and summary["latency_p95_ms"] < max_latency_ms,
         "sem dados" if not latencies else
         f"p50={summary['latency_p50_ms']:.0f} p95={summary['latency_p95_ms']:.0f} "
         f"p99={summary['latency_p99_ms']:.0f} máx={summary['latency_max_ms']:.0f} ms"),
    ]
    if step.persisted_expected is not None:
        checks.append(("InfluxDB com todos os pontos (RNF14)",
                       step.persisted_points == step.persisted_expected,
                       f"{step.persisted_points}/{step.persisted_expected}"
                       + (f", completo {step.persisted_after_s:.1f} s após o patamar"
                          if step.persisted_after_s is not None else "")))
    summary["passed"] = all(passed for _, passed, _ in checks)
    return summary, checks


class ProcessedCollector(threading.Thread):
    """Lê telemetry.device.processed desde o fim atual e guarda os eventos das bicicletas do teste."""

    def __init__(self, bootstrap, key_prefix):
        super().__init__(daemon=True)
        from confluent_kafka import Consumer, TopicPartition

        self._key_prefix = key_prefix.encode()
        self._stop_event = threading.Event()
        self._lock = threading.Lock()
        self.seen = {}
        self.duplicates = 0
        self.error = None
        self._consumer = Consumer({
            "bootstrap.servers": bootstrap,
            "group.id": f"kiq54-stress-{uuid4().hex[:8]}",
            "enable.auto.commit": False,
            "auto.offset.reset": "latest",
            "fetch.wait.max.ms": 50,
        })
        metadata = self._consumer.list_topics(PROCESSED_TOPIC, timeout=10)
        topic = metadata.topics.get(PROCESSED_TOPIC)
        if topic is None or topic.error or not topic.partitions:
            self._consumer.close()
            raise RuntimeError(f"Tópico {PROCESSED_TOPIC} indisponível em {bootstrap}")
        assignment = []
        for partition in topic.partitions:
            _, high = self._consumer.get_watermark_offsets(TopicPartition(PROCESSED_TOPIC, partition),
                                                           timeout=10, cached=False)
            assignment.append(TopicPartition(PROCESSED_TOPIC, partition, high))
        self._consumer.assign(assignment)

    def run(self):
        try:
            while not self._stop_event.is_set():
                for msg in self._consumer.consume(num_messages=1000, timeout=0.2):
                    if msg.error():
                        raise RuntimeError(f"Erro ao ler Kafka: {msg.error()}")
                    if not msg.key() or not msg.key().startswith(self._key_prefix):
                        continue
                    event = json.loads(msg.value())
                    _, record_ms = msg.timestamp()
                    with self._lock:
                        if event["eventId"] in self.seen:
                            self.duplicates += 1
                        else:
                            self.seen[event["eventId"]] = (record_ms - event["timestamp"], record_ms)
        except Exception as error:  # reportado no fim; não deixa a thread morrer em silêncio
            self.error = error
        finally:
            self._consumer.close()

    def snapshot(self):
        with self._lock:
            return dict(self.seen)

    def count_of(self, event_ids):
        with self._lock:
            return sum(1 for event_id in event_ids if event_id in self.seen)

    def stop(self):
        self._stop_event.set()
        self.join(timeout=5)


class InfluxCounter:
    """Conta, pela API v2, os pontos no InfluxDB das bicicletas do teste."""

    def __init__(self, url, token, org, bucket, run_year):
        self._url = f"{url.rstrip('/')}/api/v2/query?org={org}"
        self._token = token
        self._flux = (f'from(bucket: "{bucket}") |> range(start: -6h) '
                      f'|> filter(fn: (r) => r._measurement == "bike_telemetry" and '
                      f'r._field == "battery_level" and r.bike_id =~ /^MB-{run_year:04d}-/) '
                      f'|> group() |> count()')

    def count(self):
        request = Request(self._url, data=self._flux.encode(), method="POST", headers={
            "Authorization": f"Token {self._token}",
            "Content-Type": "application/vnd.flux",
            "Accept": "application/csv",
        })
        try:
            with urlopen(request, timeout=10) as response:
                body = response.read().decode()
        except (HTTPError, URLError, TimeoutError) as error:
            raise RuntimeError(f"InfluxDB indisponível: {error}") from error
        return parse_flux_count(body)


def parse_flux_count(body):
    """Extrai o _value de uma resposta CSV do Flux com count(); 0 quando não há linhas."""
    for row in csv.DictReader(io.StringIO(body)):
        if row.get("_value"):
            return int(row["_value"])
    return 0


def connect_mqtt(host, port, username, password, timeout):
    import paho.mqtt.client as mqtt

    connected = threading.Event()
    state = {"lock": threading.Lock(), "pending": {}, "acked": set(), "early": set()}
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=f"kiq54-stress-{uuid4().hex[:12]}")
    client.connect_timeout = timeout
    client.max_inflight_messages_set(MAX_INFLIGHT)
    client.max_queued_messages_set(0)  # sem limite: a fila é o próprio teste
    if username:
        client.username_pw_set(username, password)

    def on_connect(client, userdata, flags, reason_code, properties):
        state["reason"] = reason_code
        connected.set()

    def on_publish(client, userdata, mid, reason_code, properties):
        with state["lock"]:
            event_id = state["pending"].pop(mid, None)
            if event_id is None:
                state["early"].add(mid)  # PUBACK chegou antes de registarmos o mid
            else:
                state["acked"].add(event_id)

    client.on_connect = on_connect
    client.on_publish = on_publish
    client.connect_async(host, port, keepalive=30)
    client.loop_start()
    if not connected.wait(timeout):
        client.loop_stop()
        raise TimeoutError(f"MQTT não ligou a {host}:{port} em {timeout:g}s")
    if state["reason"].is_failure:
        client.loop_stop()
        raise RuntimeError(f"MQTT recusou a ligação: {state['reason']}")
    return client, state


def publish_step(client, state, rate, seconds, bikes, run_year, rng, stamps):
    """Publica rate msg/s durante seconds, em fatias de TICK_SECONDS, sem rajadas de recuperação
    para além do atraso de uma fatia. Devolve o StepResult (os PUBACK continuam a chegar depois)."""
    import paho.mqtt.client as mqtt

    step = StepResult(rate=rate, duration_s=seconds)
    with state["lock"]:
        state["acked"] = set()
    start = time.monotonic()
    sent = 0
    next_bike = 0
    while True:
        elapsed = time.monotonic() - start
        if elapsed >= seconds:
            break
        due = int(elapsed * rate)
        while sent < due:
            next_bike = next_bike % bikes + 1
            bike = bike_id(run_year, next_bike)
            event = make_event(bike, stamps.next(bike, time.time_ns() // 1_000_000), rng)
            info = client.publish(TOPIC_TEMPLATE.format(bike_id=bike),
                                  json.dumps(event, separators=(",", ":")), qos=1)
            if info.rc != mqtt.MQTT_ERR_SUCCESS:
                raise RuntimeError(f"MQTT recusou a publicação: {info.rc}")
            with state["lock"]:
                if info.mid in state["early"]:
                    state["early"].discard(info.mid)
                    state["acked"].add(event["eventId"])
                else:
                    state["pending"][info.mid] = event["eventId"]
            step.published.append(event["eventId"])
            sent += 1
        time.sleep(TICK_SECONDS)
    step.duration_s = time.monotonic() - start
    return step


def wait_acks(state, step, timeout):
    deadline = time.monotonic() + timeout
    expected = set(step.published)
    while time.monotonic() < deadline:
        with state["lock"]:
            if expected <= state["acked"]:
                break
        time.sleep(0.1)
    with state["lock"]:
        step.acked = expected & state["acked"]


def wait_processed(collector, step, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline and collector.count_of(step.acked) < len(step.acked):
        if collector.error:
            raise RuntimeError(f"Leitor do processed falhou: {collector.error}")
        time.sleep(0.2)


def wait_persisted(influx, step, expected_total, step_end, timeout):
    deadline = time.monotonic() + timeout
    points = influx.count()
    while points < expected_total and time.monotonic() < deadline:
        time.sleep(INFLUX_POLL_SECONDS)
        points = influx.count()
    step.persisted_points = points
    step.persisted_expected = expected_total
    if points >= expected_total:
        step.persisted_after_s = round(time.monotonic() - step_end, 2)


def parse_rates(text):
    try:
        rates = [int(value) for value in text.split(",") if value.strip()]
    except ValueError:
        rates = []
    if not rates or any(rate <= 0 for rate in rates):
        raise argparse.ArgumentTypeError("lista de cadências inteiras positivas, ex.: 250,500,1000")
    return rates


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--rates", type=parse_rates, default=parse_rates(DEFAULT_RATES),
                        help=f"cadências dos patamares em msg/s (por omissão {DEFAULT_RATES})")
    parser.add_argument("--step-seconds", type=float, default=DEFAULT_STEP_SECONDS)
    parser.add_argument("--warmup-seconds", type=float, default=DEFAULT_WARMUP_SECONDS,
                        help="aquecimento à primeira cadência, não avaliado (0 para desligar)")
    parser.add_argument("--bikes", type=int, default=DEFAULT_BIKES, help="bicicletas simuladas (1-999)")
    parser.add_argument("--max-latency-ms", type=float, default=DEFAULT_MAX_LATENCY_MS)
    parser.add_argument("--drain-timeout", type=float, default=DEFAULT_DRAIN_TIMEOUT,
                        help="espera máxima pelos PUBACK e pelo processed após cada patamar")
    parser.add_argument("--keep-going", action="store_true", help="não parar no primeiro patamar que falha")
    parser.add_argument("--kafka-bootstrap", default="localhost:9092")
    parser.add_argument("--mqtt-host", default="localhost")
    parser.add_argument("--mqtt-port", type=int, default=1883)
    parser.add_argument("--mqtt-username", default=os.getenv("MQTT_USERNAME"))
    parser.add_argument("--mqtt-password", default=os.getenv("MQTT_PASSWORD"))
    parser.add_argument("--influx-url", default="http://localhost:8086")
    parser.add_argument("--influx-token", default=os.getenv("INFLUXDB_TOKEN", "kinetiq-dev-token"))
    parser.add_argument("--influx-org", default=os.getenv("INFLUXDB_ORG", "kinetiq"))
    parser.add_argument("--influx-bucket", default=os.getenv("INFLUXDB_BUCKET", "telemetry"))
    parser.add_argument("--persist-timeout", type=float, default=DEFAULT_PERSIST_TIMEOUT)
    parser.add_argument("--no-influx", action="store_true", help="não verificar a persistência no InfluxDB")
    parser.add_argument("--seed", type=int)
    parser.add_argument("--report", type=Path, default=Path("target/kiq54-stress.json"))
    args = parser.parse_args()
    if not 1 <= args.bikes <= 999 or args.step_seconds <= 0 or args.drain_timeout <= 0:
        parser.error("--bikes entre 1 e 999; --step-seconds e --drain-timeout positivos")
    if args.mqtt_password and not args.mqtt_username:
        parser.error("--mqtt-password requer --mqtt-username")

    rng = random.Random(args.seed)
    run_year = rng.randint(9000, 9999)
    stamps = Timestamps()
    influx = None if args.no_influx else InfluxCounter(args.influx_url, args.influx_token, args.influx_org,
                                                      args.influx_bucket, run_year)
    print(f"Execução MB-{run_year}-*: patamares {args.rates} msg/s, {args.step_seconds:g} s cada, "
          f"{args.bikes} bicicletas", flush=True)

    collector = client = None
    summaries = []
    try:
        if influx is not None:
            influx.count()  # falha cedo se o InfluxDB não responder
        collector = ProcessedCollector(args.kafka_bootstrap, f"MB-{run_year:04d}-")
        collector.start()
        client, state = connect_mqtt(args.mqtt_host, args.mqtt_port, args.mqtt_username,
                                     args.mqtt_password, args.drain_timeout)
        expected_total = 0
        if args.warmup_seconds > 0:
            # Aquecimento não avaliado: o primeiro envio do Telemetry Processing cria o producer Kafka e
            # vai buscar os metadados do processed; o JIT e as ligações também aquecem aqui.
            print(f"\n== Aquecimento: {args.warmup_seconds:g} s a {args.rates[0]} msg/s (não avaliado)", flush=True)
            warmup = publish_step(client, state, args.rates[0], args.warmup_seconds, args.bikes, run_year,
                                  rng, stamps)
            warmup_end = time.monotonic()
            wait_acks(state, warmup, args.drain_timeout)
            wait_processed(collector, warmup, max(1.0, args.drain_timeout - (time.monotonic() - warmup_end)))
            expected_total += collector.count_of(warmup.acked)
            seen = collector.snapshot()
            latencies = [seen[e][0] for e in warmup.acked if e in seen]
            if latencies:
                print(f"  {len(latencies)} mensagens, latência máx. {max(latencies)} ms", flush=True)
        for rate in args.rates:
            print(f"\n== Patamar {rate} msg/s", flush=True)
            step = publish_step(client, state, rate, args.step_seconds, args.bikes, run_year, rng, stamps)
            step_end = time.monotonic()
            wait_acks(state, step, args.drain_timeout)
            wait_processed(collector, step, max(1.0, args.drain_timeout - (time.monotonic() - step_end)))
            if influx is not None:
                expected_total += collector.count_of(step.acked)
                wait_persisted(influx, step, expected_total, step_end, args.persist_timeout)
            summary, checks = summarize(step, collector.snapshot(), args.max_latency_ms)
            summaries.append(summary)
            for name, passed, detail in checks:
                print(f"  [{'OK' if passed else 'FALHA'}] {name}: {detail}", flush=True)
            print("  p95 por janela de 10 s (ms): "
                  + " ".join(str(p) for p in summary["latency_p95_per_10s"]), flush=True)
            if not summary["passed"] and not args.keep_going:
                print("  Ponto de rutura atingido; a parar (--keep-going para continuar).")
                break
    except (OSError, RuntimeError, TimeoutError) as error:
        print(f"[FALHA] {error}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("Interrompido.")
        return 130
    finally:
        if client is not None:
            client.disconnect()
            client.loop_stop()
        if collector is not None:
            collector.stop()

    sustained = [s["target_rate"] for s in summaries if s["passed"]]
    failed = [s["target_rate"] for s in summaries if not s["passed"]]
    report = {
        "run_bike_prefix": f"MB-{run_year}-",
        "bikes": args.bikes,
        "step_seconds": args.step_seconds,
        "max_latency_ms": args.max_latency_ms,
        "max_sustained_rate": max(sustained) if sustained else None,
        "breaking_rate": min(failed) if failed else None,
        "duplicates": collector.duplicates,
        "rnf15_500_msgs_passed": any(s["passed"] and s["target_rate"] >= 500 for s in summaries),
        "steps": summaries,
    }
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

    print(f"\n{'msg/s':>7} {'enviadas':>9} {'perdidas':>9} {'proc/s':>8} {'p95 ms':>7} {'p99 ms':>7} "
          f"{'Influx s':>8}  resultado")
    for s in summaries:
        print(f"{s['target_rate']:>7} {s['published']:>9} {s['lost']:>9} {s['processed_rate']:>8.0f} "
              f"{s['latency_p95_ms'] if s['latency_p95_ms'] is not None else '-':>7} "
              f"{s['latency_p99_ms'] if s['latency_p99_ms'] is not None else '-':>7} "
              f"{s['persisted_after_s'] if s['persisted_after_s'] is not None else '-':>8}  "
              f"{'OK' if s['passed'] else 'FALHA'}")
    print(f"\nMáxima cadência sustentada: {report['max_sustained_rate']} msg/s; "
          f"rutura: {report['breaking_rate'] or 'não atingida'}; duplicados: {collector.duplicates}")
    print(f"Relatório: {args.report}")
    # Com patamares de 500 msg/s ou mais, basta um deles passar (o RNF15); abaixo disso, têm de passar todos.
    if any(rate >= 500 for rate in args.rates):
        return 0 if report["rnf15_500_msgs_passed"] else 1
    return 0 if summaries and not failed else 1


if __name__ == "__main__":
    sys.exit(main())
