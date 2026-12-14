#!/usr/bin/env python3
# /// script
# requires-python = ">=3.10"
# dependencies = ["confluent-kafka==2.16.2"]
# ///
"""Prova de escalabilidade horizontal do Telemetry Processing Service (KIQ-54): RNF16 e RNF18.

Para cada número de réplicas N (por omissão 1, 2 e 3):

1. para o telemetry-processing (docker compose ... --scale telemetry-processing=0);
2. escreve diretamente em telemetry.device.raw uma fila de --messages eventos válidos. O MQTT e o
   Kafka Connect ficam de fora: o que se mede é o andar de processamento, que é o que escala;
3. arranca N réplicas com 1 thread consumidora cada (TELEMETRY_LISTENER_CONCURRENCY=1), todas no
   mesmo consumer group "telemetry-processing";
4. mede o débito com que a fila é escoada para telemetry.device.processed e, a cada segundo,
   quantos membros tem o grupo e que partições tem cada um.

O débito estável conta só os segundos em que o grupo já tem todos os consumidores que pode usar
(min(N, partições do raw)), para não medir o arranque do Spring nem os rebalanceamentos.
Como a fila é escrita com o serviço parado e é toda processada depois, cada execução também mostra
o RNF18: o broker retém as mensagens enquanto o consumidor está em baixo e nada se perde.

No fim repõe uma réplica com a concorrência por omissão.

Uso (com a infraestrutura a correr, ver docs/scalability.md):
    uv run tools/scalability_test.py
    uv run tools/scalability_test.py --replicas 1,2,3,4 --messages 60000
Sem uv: python3 -m pip install -r tools/requirements.txt && python3 tools/scalability_test.py ...
"""

import argparse
from collections import Counter
import json
import os
from pathlib import Path
import random
import shlex
import subprocess
import sys
import time
from uuid import uuid4

RAW_TOPIC = "telemetry.device.raw"
PROCESSED_TOPIC = "telemetry.device.processed"
GROUP_ID = "telemetry-processing"
SERVICE = "telemetry-processing"
DEFAULT_COMPOSE = "docker compose --profile app"
DEFAULT_REPLICAS = "1,2,3"
DEFAULT_MESSAGES = 30000
DEFAULT_BIKES = 300
DEFAULT_TIMEOUT = 300.0
DEFAULT_MIN_SPEEDUP = 1.5  # débito com o máximo de consumidores úteis vs. 1 réplica
AVEIRO = (40.6405, -8.6538)


def bike_id(run_year, index):
    return f"MB-{run_year:04d}-{index:03d}"


def make_event(bike, timestamp_ms):
    return {
        "schemaVersion": "1.0",
        "eventId": str(uuid4()),
        "bikeId": bike,
        "deviceId": "kiq54-scalability-test",
        "timestamp": timestamp_ms,
        "location": {"latitude": AVEIRO[0], "longitude": AVEIRO[1]},
        "metrics": {"speed": 15.0, "batteryLevel": 80, "odometer": 1.0},
        "status": "IN_USE",
    }


def stable_throughput(per_second, members_per_second, useful_consumers):
    """Débito médio (msg/s) nos segundos completos em que o grupo tinha useful_consumers membros.

    per_second: {segundo: mensagens recebidas}; members_per_second: {segundo: membros do grupo}.
    Ignora o primeiro e o último segundo com mensagens (são parciais). Devolve (débito, segundos)."""
    seconds = sorted(per_second)
    if len(seconds) < 3:
        return None, 0
    inner = range(seconds[0] + 1, seconds[-1])
    stable = [s for s in inner if members_per_second.get(s, 0) >= useful_consumers]
    if not stable:
        return None, 0
    return sum(per_second.get(s, 0) for s in stable) / len(stable), len(stable)


def evaluate(results, min_speedup):
    """Critérios da prova. results: lista de dicts por N, por ordem crescente de réplicas."""
    checks = []
    for r in results:
        checks.append((f"{r['replicas']} réplica(s): fila escoada sem perdas (RNF18)",
                       r["lost"] == 0, f"{r['received']}/{r['messages']}, {r['duplicates']} duplicados"))
        checks.append((f"{r['replicas']} réplica(s): {r['useful_consumers']} consumidor(es) ativos no grupo",
                       r["max_members_with_partitions"] >= r["useful_consumers"],
                       f"atribuição {r['assignment']}"))
    base = next((r for r in results if r["replicas"] == 1 and r["stable_rate"]), None)
    best = max((r for r in results if r["stable_rate"]), key=lambda r: r["useful_consumers"], default=None)
    if base and best and best is not base:
        speedup = best["stable_rate"] / base["stable_rate"]
        checks.append((f"Débito sobe com as réplicas (≥ {min_speedup:g}x com {best['useful_consumers']} "
                       "consumidores) (RNF16)", speedup >= min_speedup,
                       f"{base['stable_rate']:.0f} -> {best['stable_rate']:.0f} msg/s ({speedup:.2f}x)"))
    else:
        checks.append(("Débito sobe com as réplicas (RNF16)", False,
                       "é preciso medir 1 réplica e pelo menos mais um valor"))
    return checks


def compose(command, *args, env=None):
    full = [*shlex.split(command), *args]
    print(f"  $ {' '.join(full)}", flush=True)
    subprocess.run(full, check=True, env={**os.environ, **(env or {})},
                   stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def scale(command, replicas, concurrency):
    env = {} if concurrency is None else {"TELEMETRY_LISTENER_CONCURRENCY": str(concurrency)}
    compose(command, "up", "-d", "--no-deps", "--force-recreate", "--scale", f"{SERVICE}={replicas}",
            SERVICE, env=env)


def partition_count(admin, topic):
    metadata = admin.list_topics(topic, timeout=10)
    info = metadata.topics.get(topic)
    if info is None or info.error or not info.partitions:
        raise RuntimeError(f"Tópico {topic} indisponível")
    return len(info.partitions)


def produce_backlog(bootstrap, run_year, messages, bikes):
    from confluent_kafka import Producer

    producer = Producer({"bootstrap.servers": bootstrap, "linger.ms": 20, "acks": "all"})
    errors = []

    def delivered(error, _msg):
        if error is not None:
            errors.append(error)

    event_ids = []
    stamps = {}
    for i in range(messages):
        bike = bike_id(run_year, i % bikes + 1)
        timestamp = max(time.time_ns() // 1_000_000, stamps.get(bike, -1) + 1)
        stamps[bike] = timestamp
        event = make_event(bike, timestamp)
        event_ids.append(event["eventId"])
        while True:
            try:
                producer.produce(RAW_TOPIC, key=f"kinetiq/bikes/{bike}/telemetry",
                                 value=json.dumps(event, separators=(",", ":")), on_delivery=delivered)
                break
            except BufferError:
                producer.poll(0.1)
        producer.poll(0)
    if producer.flush(60) or errors:
        raise RuntimeError(f"Falha ao escrever a fila no {RAW_TOPIC}: {errors[:3]}")
    return set(event_ids)


def processed_consumer_at_end(bootstrap):
    from confluent_kafka import Consumer, TopicPartition

    consumer = Consumer({"bootstrap.servers": bootstrap, "group.id": f"kiq54-scal-{uuid4().hex[:8]}",
                         "enable.auto.commit": False, "auto.offset.reset": "latest"})
    count = partition_count(consumer, PROCESSED_TOPIC)
    assignment = []
    for partition in range(count):
        _, high = consumer.get_watermark_offsets(TopicPartition(PROCESSED_TOPIC, partition),
                                                 timeout=10, cached=False)
        assignment.append(TopicPartition(PROCESSED_TOPIC, partition, high))
    consumer.assign(assignment)
    return consumer


def describe_group(admin):
    """Devolve {member_id: [partições do raw]} do consumer group do serviço."""
    try:
        group = admin.describe_consumer_groups([GROUP_ID], request_timeout=5)[GROUP_ID].result()
    except Exception:  # grupo ainda a formar-se: conta como sem membros
        return {}
    members = {}
    for member in group.members:
        partitions = member.assignment.topic_partitions if member.assignment else []
        # member_id é único por consumidor; o host e o client_id podem repetir-se entre réplicas
        members[member.member_id] = sorted(
            tp.partition for tp in partitions if tp.topic == RAW_TOPIC)
    return members


def run_one(args, admin, replicas, raw_partitions, run_year):
    useful = min(replicas, raw_partitions)
    print(f"\n== {replicas} réplica(s) ({useful} consumidor(es) úteis, {raw_partitions} partições)", flush=True)
    compose(args.compose, "stop", SERVICE)
    consumer = processed_consumer_at_end(args.kafka_bootstrap)
    try:
        expected = produce_backlog(args.kafka_bootstrap, run_year, args.messages, args.bikes)
        print(f"  fila de {len(expected)} mensagens escrita no {RAW_TOPIC} com o serviço parado", flush=True)
        scale(args.compose, replicas, args.concurrency)
        started = time.monotonic()
        per_second, members_per_second = Counter(), {}
        seen, duplicates = set(), 0
        best_assignment, max_members = {}, 0
        next_describe = started
        while len(seen) < len(expected) and time.monotonic() - started < args.timeout:
            now = time.monotonic()
            if now >= next_describe:
                members = describe_group(admin)
                active = {m: p for m, p in members.items() if p}
                members_per_second[int(now - started)] = len(active)
                if len(active) >= max_members:
                    # Guarda também os membros sem partições: acima do nº de partições ficam inativos
                    max_members, best_assignment = len(active), members
                next_describe = now + 1
            for msg in consumer.consume(num_messages=1000, timeout=0.2):
                if msg.error():
                    raise RuntimeError(f"Erro ao ler Kafka: {msg.error()}")
                event_id = json.loads(msg.value()).get("eventId")
                if event_id not in expected:
                    continue
                if event_id in seen:
                    duplicates += 1
                    continue
                seen.add(event_id)
                per_second[int(time.monotonic() - started)] += 1
    finally:
        consumer.close()
    rate, stable_seconds = stable_throughput(per_second, members_per_second, useful)
    seconds = sorted(per_second)
    drain_s = (seconds[-1] - seconds[0] + 1) if seconds else None
    result = {
        "replicas": replicas,
        "useful_consumers": useful,
        "messages": len(expected),
        "received": len(seen),
        "lost": len(expected) - len(seen),
        "duplicates": duplicates,
        "drain_seconds": drain_s,
        "overall_rate": round(len(seen) / drain_s, 1) if drain_s else None,
        "stable_rate": round(rate, 1) if rate else None,
        "stable_seconds": stable_seconds,
        "max_members_with_partitions": max_members,
        # c1, c2, ...: um por consumidor do grupo, por ordem das partições (os sem partições no fim)
        "assignment": {f"c{i}": parts for i, parts in enumerate(
            sorted(best_assignment.values(), key=lambda p: (not p, p)), start=1)},
    }
    print(f"  {result['received']}/{result['messages']} em {drain_s} s; débito estável "
          f"{result['stable_rate']} msg/s ({stable_seconds} s com {useful} consumidores); "
          f"partições {result['assignment']}", flush=True)
    return result


def parse_replicas(text):
    try:
        values = sorted({int(value) for value in text.split(",") if value.strip()})
    except ValueError:
        values = []
    if not values or values[0] < 1:
        raise argparse.ArgumentTypeError("lista de inteiros positivos, ex.: 1,2,3")
    return values


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--replicas", type=parse_replicas, default=parse_replicas(DEFAULT_REPLICAS))
    parser.add_argument("--messages", type=int, default=DEFAULT_MESSAGES, help="tamanho da fila por execução")
    parser.add_argument("--bikes", type=int, default=DEFAULT_BIKES, help="bicicletas (chaves) da fila, 1-999")
    parser.add_argument("--concurrency", type=int, default=1, help="threads consumidoras por réplica")
    parser.add_argument("--timeout", type=float, default=DEFAULT_TIMEOUT, help="espera máxima por execução")
    parser.add_argument("--min-speedup", type=float, default=DEFAULT_MIN_SPEEDUP)
    parser.add_argument("--kafka-bootstrap", default="localhost:9092")
    parser.add_argument("--compose", default=DEFAULT_COMPOSE, help="comando do Compose")
    parser.add_argument("--report", type=Path, default=Path("target/kiq54-scalability.json"))
    args = parser.parse_args()
    if args.messages < 1 or not 1 <= args.bikes <= 999 or args.concurrency < 1 or args.timeout <= 0:
        parser.error("--messages e --concurrency positivos; --bikes entre 1 e 999")

    from confluent_kafka.admin import AdminClient

    admin = AdminClient({"bootstrap.servers": args.kafka_bootstrap})
    run_year = random.randint(9000, 9999)
    results = []
    try:
        raw_partitions = partition_count(admin, RAW_TOPIC)
        if args.replicas[-1] > raw_partitions:
            print(f"Nota: {RAW_TOPIC} tem {raw_partitions} partições; acima disso as réplicas extra ficam "
                  "sem partições (é o limite que o teste deve mostrar).")
        for replicas in args.replicas:
            results.append(run_one(args, admin, replicas, raw_partitions, run_year))
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        stderr = getattr(error, "stderr", None)
        print(f"[FALHA] {error}" + (f"\n{stderr.decode(errors='replace')}" if stderr else ""), file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("Interrompido.")
        return 130
    finally:
        print("\nA repor 1 réplica com a concorrência por omissão...", flush=True)
        try:
            scale(args.compose, 1, None)
        except (OSError, subprocess.CalledProcessError) as error:
            print(f"[AVISO] não foi possível repor o serviço: {error}", file=sys.stderr)

    checks = evaluate(results, args.min_speedup)
    base = next((r["stable_rate"] for r in results if r["replicas"] == 1 and r["stable_rate"]), None)
    print(f"\n{'réplicas':>8} {'úteis':>6} {'estável msg/s':>14} {'speedup':>8} {'escoamento s':>13} {'perdidas':>9}")
    for r in results:
        speedup = f"{r['stable_rate'] / base:.2f}x" if base and r["stable_rate"] else "-"
        print(f"{r['replicas']:>8} {r['useful_consumers']:>6} {r['stable_rate'] or '-':>14} {speedup:>8} "
              f"{r['drain_seconds'] or '-':>13} {r['lost']:>9}")
    print()
    for name, passed, detail in checks:
        print(f"  [{'OK' if passed else 'FALHA'}] {name}: {detail}")
    passed = all(ok for _, ok, _ in checks)
    report = {"raw_partitions": raw_partitions, "messages": args.messages, "concurrency": args.concurrency,
              "results": results, "checks": [{"name": n, "passed": ok, "detail": d} for n, ok, d in checks],
              "passed": passed}
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"\nRelatório: {args.report}")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
