#!/usr/bin/env python3
"""List local account names, emails, roles and status; never select password hashes."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
from urllib.parse import unquote, urlsplit


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("/tmp/ubicate-local-users.json"))
    args = parser.parse_args()
    backend = Path(__file__).resolve().parents[1]
    try:
        values = {}
        for line in (backend / ".env").read_text(encoding="utf-8-sig").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip().strip("\"'")
        for key in ("DB_URL", "DB_USERNAME", "DB_PASSWORD"):
            if key in os.environ:
                values[key] = os.environ[key]
        target = urlsplit(values["DB_URL"].removeprefix("jdbc:"))
        if target.hostname not in ("localhost", "127.0.0.1", "::1"):
            raise ValueError("La configuración no apunta a una base local")
        query = """
            SELECT COALESCE(json_agg(x), '[]'::json) FROM (
                SELECT u.id, u.nombre, u.correo_institucional,
                       r.nombre AS rol, u.estado_usuario,
                       u.requiere_definir_contrasenia,
                       u.notificaciones_activas
                FROM usuario u LEFT JOIN rol r ON r.id=u.rol_id
                ORDER BY u.id
            ) x;
        """
        result = subprocess.run(
            ["psql", "-X", "-A", "-t", "-v", "ON_ERROR_STOP=1",
             "-h", target.hostname, "-p", str(target.port or 5432),
             "-U", values["DB_USERNAME"], "-d", unquote(target.path.lstrip("/"))],
            input=query, text=True, capture_output=True, timeout=15,
            env=dict(os.environ, PGPASSWORD=values.get("DB_PASSWORD", ""),
                     PGCONNECT_TIMEOUT="5",
                     PGOPTIONS="-c default_transaction_read_only=on -c statement_timeout=5000"),
        )
        if result.returncode:
            print("No se pudo consultar PostgreSQL local; comprueba que está activo y que .env es correcto.", file=sys.stderr)
            return 1
        report = {"host": target.hostname, "database": unquote(target.path.lstrip("/")),
                  "users": json.loads(result.stdout)}
        args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
        args.output.chmod(0o600)
        print("Base:", report["host"], "/", report["database"])
        for user in report["users"]:
            print(f"{user['id']} | {user['nombre']} | {user['correo_institucional']} | "
                  f"{user['rol']} | {user['estado_usuario']} | "
                  f"requiere definir contraseña: {user['requiere_definir_contrasenia']}")
        print("Total:", len(report["users"]))
        print("Reporte sin contraseñas ni tokens:", args.output)
        return 0
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as error:
        print("No se pudo generar el listado:", type(error).__name__, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
