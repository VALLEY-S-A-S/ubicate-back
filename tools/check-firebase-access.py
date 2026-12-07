#!/usr/bin/env python3
"""Read-only FCM preflight using ADC; never prints or saves access tokens."""
import argparse
import json
from pathlib import Path
import subprocess
import sys
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


def request_json(url, token, quota_project, payload=None):
    headers = {
        "Authorization": "Bearer " + token,
        "x-goog-user-project": quota_project,
        "Content-Type": "application/json",
    }
    request = Request(url, headers=headers,
                      data=None if payload is None else json.dumps(payload).encode())
    try:
        with urlopen(request, timeout=30) as response:
            return {"http_status": response.status, "data": json.load(response)}
    except HTTPError as error:
        try:
            detail = json.loads(error.read()).get("error", {})
        except (ValueError, AttributeError):
            detail = {}
        return {"http_status": error.code, "error": detail.get("status", "HTTP_ERROR"),
                "message": detail.get("message", "")[:500]}
    except URLError:
        return {"http_status": None, "error": "NETWORK_ERROR"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("/tmp/ubicate-firebase-access.json"))
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[2]
    client = root / "ubicate-movil/app/google-services.json"
    try:
        config = json.loads(client.read_text())
        project = config["project_info"]["project_id"]
        number = config["project_info"]["project_number"]
        if not str(number).isdigit():
            raise ValueError("Invalid project number")
        credentials = subprocess.run(
            ["gcloud", "auth", "application-default", "print-access-token"],
            capture_output=True, text=True, timeout=90, check=True,
        )
        token = credentials.stdout.strip()
        if not token:
            raise ValueError("No ADC token returned")
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as error:
        print("No se pudo preparar la comprobación:", type(error).__name__, file=sys.stderr)
        print("Verifica google-services.json y gcloud auth application-default login.", file=sys.stderr)
        return 1

    permission = "cloudmessaging.messages.create"
    iam = request_json(
        "https://cloudresourcemanager.googleapis.com/v1/projects/" + project + ":testIamPermissions",
        token, project, {"permissions": [permission]},
    )
    service = request_json(
        "https://serviceusage.googleapis.com/v1/projects/" + str(number) + "/services/fcm.googleapis.com",
        token, project,
    )
    allowed = permission in iam.get("data", {}).get("permissions", []) if iam.get("http_status") == 200 else None
    state = service.get("data", {}).get("state", "UNKNOWN")
    report = {"project_id": project, "can_send_fcm": allowed, "fcm_api_state": state,
              "iam_check": iam, "service_check": service}
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
    print("Proyecto:", project)
    print("Permiso de envío:", {True: "OK", False: "FALTA", None: "NO VERIFICADO"}[allowed])
    print("API FCM:", state)
    print("Resultado sin tokens:", args.output)
    print("No se enviaron notificaciones ni se modificaron permisos o APIs.")
    return 0 if allowed is True and state == "ENABLED" else 1


if __name__ == "__main__":
    sys.exit(main())
