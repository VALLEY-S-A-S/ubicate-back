#!/usr/bin/env python3
"""Inspect the connected test phone and its local push registration without exposing tokens."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from urllib.parse import unquote, urlsplit
from urllib.request import ProxyHandler, build_opener
import uuid
import xml.etree.ElementTree as ET

PACKAGE = "com.valley.ubicate"
ROOT = Path(__file__).resolve().parents[2]
ADB = Path.home() / "Android/Sdk/platform-tools/adb"


def run(args, *, env=None, input=None, timeout=30):
    return subprocess.run([str(a) for a in args], input=input, env=env,
                          text=True, capture_output=True, timeout=timeout)


def database_report(installation):
    values = {}
    for line in (ROOT / "ubicate-back/.env").read_text(encoding="utf-8-sig").splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip().strip("\"'")
    for key in ("DB_URL", "DB_USERNAME", "DB_PASSWORD"):
        if key in os.environ:
            values[key] = os.environ[key]
    url = urlsplit(values["DB_URL"].removeprefix("jdbc:"))
    if url.hostname not in ("localhost", "127.0.0.1", "::1"):
        return {"error": "Database is not local; inspection skipped"}
    installation = str(uuid.UUID(installation))
    sql = """
      SELECT json_build_object(
        'registration', (SELECT row_to_json(x) FROM (
          SELECT d.usuario_id, d.activo,
                 d.expira_en > now() AS session_current,
                 d.token_version = u.token_version AS version_current,
                 u.notificaciones_activas AS preference_enabled,
                 u.estado_usuario AS account_state,
                 NOT u.requiere_definir_contrasenia AS password_ready,
                 length(d.token) > 0 AS has_fcm_token,
                 d.vinculo_id::text AS binding
          FROM dispositivo_push d JOIN usuario u ON u.id=d.usuario_id
          WHERE d.instalacion_id='%s'::uuid
        ) x),
        'deliveries', COALESCE((SELECT json_agg(x) FROM (
          SELECT categoria, evento, notificacion_id, recurso_id, estado, intentos, error
          FROM envio_push WHERE instalacion_id='%s'::uuid
          ORDER BY id DESC LIMIT 20
        ) x), '[]'::json));
    """ % (installation, installation)
    env = dict(os.environ, PGPASSWORD=values.get("DB_PASSWORD", ""),
               PGCONNECT_TIMEOUT="5",
               PGOPTIONS="-c default_transaction_read_only=on -c statement_timeout=5000")
    result = run(["psql", "-X", "-A", "-t", "-v", "ON_ERROR_STOP=1",
                  "-h", url.hostname, "-p", str(url.port or 5432),
                  "-U", values["DB_USERNAME"], "-d", unquote(url.path.lstrip("/"))],
                 input=sql, env=env, timeout=15)
    if result.returncode:
        return {"error": "Local database check failed", "exit_code": result.returncode}
    return json.loads(result.stdout)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", help="Only needed when several devices are attached")
    parser.add_argument("--output", type=Path, default=Path("/tmp/ubicate-firebase-device.json"))
    args = parser.parse_args()
    report = {}
    try:
        devices = run([ADB, "devices"])
        if devices.returncode:
            raise RuntimeError("ADB no disponible; revisa conexión USB y autorización")
        ready = [line.split()[0] for line in devices.stdout.splitlines()[1:]
                 if len(line.split()) >= 2 and line.split()[1] == "device"]
        if args.serial:
            if args.serial not in ready:
                raise RuntimeError("El dispositivo seleccionado no está autorizado")
            serial = args.serial
        elif len(ready) != 1:
            raise RuntimeError("Se requiere un único dispositivo autorizado; usa --serial si hay varios")
        else:
            serial = ready[0]

        def adb(*command):
            return run([ADB, "-s", serial, *command])

        report["phone_connected"] = True
        report["android_sdk"] = int(adb("shell", "getprop", "ro.build.version.sdk").stdout.strip())
        report["usb_reverse_ready"] = adb("reverse", "tcp:8080", "tcp:8080").returncode == 0
        try:
            opener = build_opener(ProxyHandler({}))
            with opener.open("http://127.0.0.1:8080/api/health", timeout=5) as response:
                report["backend_health"] = json.load(response).get("status")
        except Exception:
            report["backend_health"] = "unreachable"

        paths = adb("shell", "pm", "path", PACKAGE).stdout.splitlines()
        paths = [line.removeprefix("package:").strip() for line in paths if line.startswith("package:")]
        report["app_installed"] = bool(paths)
        if not paths:
            raise RuntimeError("La app no está instalada")
        apk = ROOT / "ubicate-movil/app/build/outputs/apk/debug/app-debug.apk"
        apk_path = paths[0]
        # Pass only the package-manager supplied APK path after strict validation.
        if not re.fullmatch(r"/[A-Za-z0-9_./=+~-]+\.apk", apk_path):
            raise RuntimeError("Ruta APK inesperada")
        installed_hash = adb("shell", "sha256sum", apk_path).stdout.split()
        report["latest_apk_installed"] = (
            bool(installed_hash) and apk.exists()
            and installed_hash[0] == hashlib.sha256(apk.read_bytes()).hexdigest())
        permission = adb("shell", "dumpsys", "package", PACKAGE).stdout
        report["notification_permission_granted"] = (
            report["android_sdk"] < 33
            or bool(re.search(r"android\.permission\.POST_NOTIFICATIONS:\s+granted=true", permission)))
        appops = adb("shell", "cmd", "appops", "get", PACKAGE, "POST_NOTIFICATION").stdout
        report["notifications_blocked_by_appops"] = bool(re.search(r"POST_NOTIFICATION:\s*(deny|ignore|errored)", appops))

        prefs = adb("shell", "run-as", PACKAGE, "cat", "shared_prefs/ubicate_push.xml")
        if prefs.returncode:
            report["local_binding_present"] = False
            report["registration_note"] = "Abre la app, inicia sesión y permite notificaciones"
        else:
            strings = {node.get("name"): node.text or "" for node in ET.fromstring(prefs.stdout).findall("string")}
            report["local_binding_present"] = bool(strings.get("vinculo"))
            report["local_session_guard_present"] = bool(strings.get("session"))
            seen = json.loads(strings.get("seen_expirations", "{}"))
            report["messages_seen_count"] = len(seen)
            report["received_notifications"] = []
            for key in seen:
                parts = key.split(":")
                if (len(parts) == 3 and parts[0] == strings.get("vinculo")
                        and parts[1] in ("REPORTE", "RESERVA") and parts[2].isdigit()):
                    report["received_notifications"].append({
                        "categoria": parts[1], "notificacion_id": int(parts[2])})
            if strings.get("installation"):
                report["database"] = database_report(strings["installation"])
                registration = report["database"].get("registration")
                if registration:
                    report["binding_matches_server"] = registration.pop("binding", None) == strings.get("vinculo")
    except (OSError, ValueError, KeyError, RuntimeError, subprocess.SubprocessError, ET.ParseError) as error:
        report["error"] = str(error) if isinstance(error, RuntimeError) else type(error).__name__

    registration = report.get("database", {}).get("registration") or {}
    report["ready_for_delivery_test"] = (
        "error" not in report
        and report.get("backend_health") == "ok"
        and all(report.get(key) is True for key in (
            "usb_reverse_ready", "latest_apk_installed", "notification_permission_granted",
            "local_binding_present", "local_session_guard_present", "binding_matches_server"))
        and not report.get("notifications_blocked_by_appops", True)
        and all(registration.get(key) is True for key in (
            "activo", "session_current", "version_current", "preference_enabled",
            "password_ready", "has_fcm_token"))
        and registration.get("account_state") == "VERIFICADO"
    )
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
    args.output.chmod(0o600)
    print(json.dumps(report, indent=2, ensure_ascii=False))
    print("Reporte sin tokens:", args.output)
    print("No se modificó la base de datos ni se enviaron notificaciones.")
    return 0 if report["ready_for_delivery_test"] else 1


if __name__ == "__main__":
    sys.exit(main())
