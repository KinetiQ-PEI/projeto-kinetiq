#!/usr/bin/env python3
# /// script
# requires-python = ">=3.10"
# dependencies = []
# ///
"""Ensaio automático da demo da MS4, pela API Gateway (como a dashboard).

Corre o cenário do README ("Demo MS4") sem browser:

1. as bicicletas do simulador têm posições recentes (GET /bikes);
2. aparece um alerta UNAUTHORIZED_ZONE na CONSTRUCTION_SITE (GET /alerts?status=open);
3. o operador abre um ticket a partir do alerta e a bicicleta passa a IN_MAINTENANCE, com histórico;
4. o técnico faz claim e resolve (REPAIRED) e a bicicleta volta a AVAILABLE.

Requer o Compose com o perfil app e o simulador a correr (ver o README). Só usa a biblioteca padrão.
Mexe nos dados (abre e resolve um ticket): serve para ensaiar, a demo ao vivo faz-se depois do zero.
Termina com código 0 se tudo passar e 1 no primeiro passo que falhe.
"""

import argparse
from datetime import datetime
import json
import re
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode
from urllib.request import Request, urlopen

REALM = "kinetiq"
CLIENT_ID = "kinetiq-api"
CLIENT_SECRET = "kinetiq-api-dev-secret"  # só para desenvolvimento local (README, secção Keycloak)
RESTRICTED_ZONE = "CONSTRUCTION_SITE"
FRESH_POSITION_SECONDS = 30
POLL_SECONDS = 3


class StepFailed(Exception):
    pass


def http(method, url, *, token=None, body=None, form=None, timeout=10):
    headers = {"Accept": "application/json"}
    data = None
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode()
    if form is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded"
        data = urlencode(form).encode()
    try:
        with urlopen(Request(url, data=data, headers=headers, method=method), timeout=timeout) as response:
            raw = response.read()
            return json.loads(raw) if raw else None
    except HTTPError as error:
        detail = error.read().decode(errors="replace")[:300]
        raise StepFailed(f"{method} {url} respondeu {error.code}: {detail}") from error
    except (URLError, TimeoutError) as error:
        raise StepFailed(f"{method} {url} falhou: {error}") from error


class Api:
    def __init__(self, gateway, keycloak):
        self.gateway = gateway.rstrip("/")
        self.keycloak = keycloak.rstrip("/")

    def token(self, username):
        response = http("POST", f"{self.keycloak}/realms/{REALM}/protocol/openid-connect/token", form={
            "grant_type": "password",
            "client_id": CLIENT_ID,
            "client_secret": CLIENT_SECRET,
            "username": username,
            "password": username,
        })
        return response["access_token"]

    def get(self, path, token):
        return http("GET", f"{self.gateway}/api{path}", token=token)

    def post(self, path, token, body=None):
        return http("POST", f"{self.gateway}/api{path}", token=token, body=body)


def bike_path(bike_id, resource):
    return f"/bikes/{quote(bike_id, safe='')}/{resource}"


def parse_instant(value):
    """Instant do Spring (ex.: 2026-12-14T17:26:01.123456789Z) → segundos desde a época.

    O Python 3.10 só lê frações de 3 ou 6 dígitos e não aceita o "Z": corta para microssegundos.
    """
    text = re.sub(r"(\.\d{1,6})\d*", r"\1", value).replace("Z", "+00:00")
    text = re.sub(r"\.(\d{1,5})(?=\+)", lambda m: "." + m.group(1).ljust(6, "0"), text)
    return datetime.fromisoformat(text).timestamp()


def wait_for(description, check, timeout):
    """Repete check() até devolver algo diferente de None ou acabar o tempo."""
    deadline = time.monotonic() + timeout
    while True:
        result = check()
        if result is not None:
            return result
        if time.monotonic() >= deadline:
            raise StepFailed(f"{description}: nada ao fim de {timeout:.0f} s")
        time.sleep(POLL_SECONDS)


def step_moving_bikes(api, operator, timeout):
    def moving():
        now = time.time()
        bikes = api.get("/bikes", operator)
        fresh = [b for b in bikes
                 if b.get("positionAt") and now - parse_instant(b["positionAt"]) <= FRESH_POSITION_SECONDS]
        return fresh or None

    fresh = wait_for("bicicletas com posição recente (o simulador está a correr?)", moving, timeout)
    names = ", ".join(f"{b['bikeId']} ({b.get('zoneCode') or 'sem zona'})" for b in fresh)
    print(f"[1] {len(fresh)} bicicleta(s) com posição dos últimos {FRESH_POSITION_SECONDS} s: {names}")


def step_unauthorized_zone_alert(api, operator, timeout):
    def alert():
        alerts = api.get("/alerts?status=open", operator)
        matches = [a for a in alerts
                   if a["alertType"] == "UNAUTHORIZED_ZONE" and a.get("zoneId") == RESTRICTED_ZONE
                   and a.get("handling") == "OPEN"]
        return max(matches, key=lambda a: a["timestamp"]) if matches else None

    found = wait_for(f"alerta UNAUTHORIZED_ZONE em {RESTRICTED_ZONE}", alert, timeout)
    age = time.time() - found["timestamp"] / 1000
    print(f"[2] Alerta {found['alertId']}: {found['bikeId']} — {found.get('details')} (há {age:.0f} s)")
    return found


def step_open_ticket(api, operator, alert):
    bike_id = alert["bikeId"]
    before = api.get(bike_path(bike_id, "state"), operator)["state"]
    if before != "AVAILABLE":
        raise StepFailed(f"{bike_id} está {before}; o cenário precisa dela AVAILABLE para ir já para manutenção")
    ticket = api.post("/maintenance-tickets", operator,
                      {"bikeId": bike_id, "alertId": alert["alertId"], "reason": "Demo MS4: entrou na zona de obras"})
    state = api.get(bike_path(bike_id, "state"), operator)["state"]
    if state != "IN_MAINTENANCE":
        raise StepFailed(f"ticket {ticket['code']} aberto, mas {bike_id} ficou {state}")
    last = api.get(bike_path(bike_id, "transitions"), operator)[0]
    if last["toState"] != "IN_MAINTENANCE":
        raise StepFailed(f"o histórico de {bike_id} não mostra a ida para manutenção: {last}")
    print(f"[3] Ticket {ticket['code']} ({ticket['status']}) → {bike_id}: "
          f"{last['fromState']} → {last['toState']} ({last['event']}, por {last['actorRole']})")
    return ticket


def step_resolve(api, operator, technician, ticket):
    bike_id = ticket["bikeId"]
    path = f"/maintenance-tickets/{quote(ticket['ticketId'], safe='')}"
    claimed = api.post(f"{path}/claim", technician)
    resolved = api.post(f"{path}/resolve", technician, {"resolution": "REPAIRED", "notes": "Demo MS4"})
    state = api.get(bike_path(bike_id, "state"), operator)["state"]
    if resolved["status"] != "RESOLVED" or state != "AVAILABLE":
        raise StepFailed(f"ticket {resolved['status']}, {bike_id} ficou {state} (esperado RESOLVED e AVAILABLE)")
    still_open = [a for a in api.get("/alerts?status=open", operator) if a["alertId"] == ticket.get("alertId")]
    if still_open:
        raise StepFailed(f"o alerta {ticket['alertId']} continua na lista de alertas abertos")
    print(f"[4] {claimed['status']} → {resolved['status']} por {resolved.get('assignedToName')}: {bike_id} AVAILABLE")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--gateway", default="http://localhost:8080", help="API Gateway (por omissão: %(default)s)")
    parser.add_argument("--keycloak", default="http://localhost:8180", help="Keycloak (por omissão: %(default)s)")
    parser.add_argument("--bikes-timeout", type=float, default=60,
                        help="segundos à espera de posições recentes (por omissão: %(default)s)")
    parser.add_argument("--alert-timeout", type=float, default=180,
                        help="segundos à espera do alerta (por omissão: %(default)s; com SIM_SEED=164 chega em ~1 min)")
    args = parser.parse_args()

    api = Api(args.gateway, args.keycloak)
    started = time.monotonic()
    try:
        operator = api.token("operator")
        step_moving_bikes(api, operator, args.bikes_timeout)
        alert = step_unauthorized_zone_alert(api, operator, args.alert_timeout)
        operator = api.token("operator")  # o token dura 15 min; a espera pelo alerta pode ser longa
        ticket = step_open_ticket(api, operator, alert)
        step_resolve(api, operator, api.token("technician"), ticket)
    except StepFailed as error:
        print(f"FALHOU: {error}", file=sys.stderr)
        return 1
    print(f"OK: cenário completo em {time.monotonic() - started:.0f} s")
    return 0


if __name__ == "__main__":
    sys.exit(main())
