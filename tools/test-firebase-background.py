#!/usr/bin/env python3
"""Cancel one selected local reservation while the test phone app is in background."""
import argparse
from datetime import datetime
import getpass
import json
from pathlib import Path
import subprocess
import sys
import time
from urllib.error import HTTPError
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parents[2]
ADB = Path.home() / "Android/Sdk/platform-tools/adb"
PACKAGE = "com.valley.ubicate"
BASE = "http://127.0.0.1:8080"


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def api(method, route, token=None, body=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    request = Request(BASE + route, method=method, headers=headers,
                      data=json.dumps(body).encode() if body is not None else None)
    try:
        with build_opener(ProxyHandler({}), NoRedirect()).open(request, timeout=45) as response:
            return json.load(response)
    except HTTPError as error:
        # Never print request bodies, credentials or raw authentication responses.
        raise RuntimeError(f"API local: HTTP {error.code} en {route}") from None


def inspect(serial, output):
    command = [sys.executable, str(ROOT / "ubicate-back/tools/check-firebase-device.py"),
               "--serial", serial, "--output", str(output)]
    subprocess.run(command, capture_output=True, text=True, timeout=120)
    if not output.exists():
        raise RuntimeError("No se pudo generar el diagnóstico del teléfono")
    return json.loads(output.read_text())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--email", required=True, help="Same account currently logged in on the phone")
    parser.add_argument("--serial", help="Optional ADB device serial")
    args = parser.parse_args()
    if not sys.stdin.isatty():
        print("Ejecuta este comando en una terminal interactiva para proteger tu contraseña.")
        return 1
    output = Path("/tmp/ubicate-firebase-background.json")
    diagnostic = Path("/tmp/ubicate-firebase-background-device.json")
    output.unlink(missing_ok=True)
    diagnostic.unlink(missing_ok=True)
    report = {"backend": BASE, "event_requested": "CANCELACION", "reservation_cancelled": False,
              "stage": "device_connection"}
    try:
        devices = subprocess.run([str(ADB), "devices"], capture_output=True, text=True,
                                 timeout=15, check=True)
        ready = [line.split()[0] for line in devices.stdout.splitlines()[1:]
                 if len(line.split()) >= 2 and line.split()[1] == "device"]
        serial = args.serial or (ready[0] if len(ready) == 1 else None)
        if serial not in ready:
            raise RuntimeError("Conecta un único teléfono autorizado o utiliza --serial")
        report["stage"] = "device_preflight"
        before = inspect(serial, diagnostic)
        if not before.get("ready_for_delivery_test"):
            raise RuntimeError("El teléfono todavía no está listo; revisa " + str(diagnostic))
        report["stage"] = "login"
        password = getpass.getpass("Contraseña de tu cuenta LOCAL (no se guarda): ")
        session = api("POST", "/api/auth/login", body={
            "correoInstitucional": args.email, "contrasenia": password})
        del password
        token = session.get("token")
        phone_user = before["database"]["registration"]["usuario_id"]
        if not token or session.get("id") != phone_user:
            raise RuntimeError("La cuenta autenticada no coincide con la sesión del teléfono")

        report["stage"] = "reservation_selection"
        now = datetime.now(ZoneInfo("America/Bogota"))
        candidates = []
        for item in api("GET", "/api/reservas/mis-reservas", token):
            start = datetime.fromisoformat(item["fecha"] + "T" + item["horaInicio"])
            if item.get("estado") == "CONFIRMADA" and start.replace(tzinfo=now.tzinfo) > now:
                candidates.append(item)
        if not candidates:
            raise RuntimeError("Crea primero una reserva futura de prueba en la app y repite")
        print("Reservas futuras de TU cuenta. Selecciona únicamente una reserva de prueba:")
        for item in candidates:
            print(f"  {item['id']}: {item['espacioNombre']} | {item['fecha']} "
                  f"{item['horaInicio']} | {item.get('descripcionEvento') or ''}")
        selected = input("ID de la reserva que deseas CANCELAR (Enter para salir): ").strip()
        if not selected:
            print("Prueba cancelada; no se modificó ninguna reserva.")
            return 0
        reservation = next((item for item in candidates if str(item["id"]) == selected), None)
        if not reservation:
            raise RuntimeError("El ID no corresponde a una de las reservas mostradas")
        reservation_id = int(reservation["id"])

        # HOME backgrounds the app without force-stopping it (which disables FCM delivery).
        report["stage"] = "background_home"
        home = subprocess.run([str(ADB), "-s", serial, "shell", "input", "keyevent", "KEYCODE_HOME"],
                              capture_output=True, text=True, timeout=15)
        if home.returncode:
            report["home_automation_exit_code"] = home.returncode
            report["home_automation_error"] = home.stderr.strip()[:1200]
            print("ADB no pudo pulsar Inicio automáticamente.")
            input("Pulsa Inicio/Home en el celular, sin cerrar sesión, y después Enter aquí: ")
        time.sleep(2)
        report["stage"] = "background_verification"
        activity = subprocess.run([str(ADB), "-s", serial, "shell", "dumpsys", "activity", "activities"],
                                  capture_output=True, text=True, timeout=15, check=True)
        resumed = [line for line in activity.stdout.splitlines()
                   if "mResumedActivity" in line or "topResumedActivity" in line]
        if not resumed or any(PACKAGE in line for line in resumed):
            raise RuntimeError("No se pudo confirmar que la app esté en segundo plano; no se cancela la reserva")
        report["app_background_confirmed_before_event"] = True
        print("App en segundo plano. No la abras hasta que llegue la notificación.")
        report["stage"] = "reservation_cancellation"
        result = api("PATCH", f"/api/reservas/{reservation_id}/cancelar", token)
        if result.get("estado") != "CANCELADA":
            raise RuntimeError("La API no confirmó la cancelación")
        report.update(reservation_id=reservation_id, reservation_cancelled=True)
        report["stage"] = "waiting_for_delivery"
        print("Reserva cancelada por la API local. Esperando recepción hasta 30 segundos...")
        for _ in range(6):
            time.sleep(5)
            diagnostic.unlink(missing_ok=True)
            after = inspect(serial, diagnostic)
            deliveries = [item for item in after.get("database", {}).get("deliveries", [])
                          if item.get("categoria") == "RESERVA"
                          and item.get("evento") == "CANCELACION"
                          and item.get("recurso_id") == reservation_id]
            received = {item["notificacion_id"] for item in after.get("received_notifications", [])
                        if item["categoria"] == "RESERVA"}
            report["deliveries"] = deliveries
            report["received_on_phone"] = any(
                item.get("estado") == "ENVIADO" and item["notificacion_id"] in received
                for item in deliveries)
            if report["received_on_phone"]:
                break
        report.setdefault("received_on_phone", False)
        report["stage"] = "completed" if report["received_on_phone"] else "delivery_timeout"
        print("Recepción registrada por la app:", report["received_on_phone"])
        print("Confirma visualmente el aviso y toca la notificación para verificar el detalle.")
    except subprocess.CalledProcessError as error:
        report["error"] = "Comando ADB falló en " + report["stage"]
        report["command_exit_code"] = error.returncode
        report["command_error"] = (error.stderr or "").strip()[:1200]
        print(report["error"], file=sys.stderr)
        if report["command_error"]:
            print(report["command_error"], file=sys.stderr)
    except (OSError, ValueError, KeyError, RuntimeError, subprocess.SubprocessError) as error:
        report["error"] = str(error) if isinstance(error, RuntimeError) else type(error).__name__
        print(report["error"], file=sys.stderr)
    output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
    output.chmod(0o600)
    print("Reporte sin contraseña ni token:", output)
    return 0 if report.get("received_on_phone") else 1


if __name__ == "__main__":
    sys.exit(main())
