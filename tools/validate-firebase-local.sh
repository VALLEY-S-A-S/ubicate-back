#!/usr/bin/env bash
# Run from a regular host terminal, not the restricted agent environment.
# Uses isolated test databases; does not start the application or load Firebase keys.
set -uo pipefail

selection="${1:-all}"
case "$selection" in
    all|backend|sql|android) ;;
    *) printf 'Uso: bash %s [all|backend|sql|android]\n' "$0" >&2; exit 2 ;;
esac

backend_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
mobile_dir="$(dirname -- "$backend_dir")/ubicate-movil"
results_dir="$(mktemp -d /tmp/ubicate-firebase-validation.XXXXXX)"
printf '%s\n' "$results_dir" > /tmp/ubicate-firebase-validation-latest.txt
printf 'check\tstatus\texit_code\n' > "$results_dir/status.tsv"
failed=0
blocked=0

# Keep the integration-test defaults (disposable Testcontainers databases).
# Do not inherit overrides pointing tests at a persistent database.
while IFS= read -r test_variable; do
    if [[ "$test_variable" == TEST_DB_* ]]; then
        unset "$test_variable"
    fi
done < <(compgen -e)

if [[ -d /usr/lib/jvm/java-21-openjdk ]]; then
    export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
    export PATH="$JAVA_HOME/bin:$PATH"
fi

run_check() {
    local name="$1" directory="$2" result
    shift 2
    printf '\nEjecutando %s...\n' "$name"
    (cd -- "$directory" && "$@") > "$results_dir/$name.log" 2>&1
    result=$?
    if ((result == 0)); then
        printf '%s\tPASS\t0\n' "$name" >> "$results_dir/status.tsv"
        printf 'PASS: %s\n' "$name"
    else
        failed=$((failed + 1))
        printf '%s\tFAIL\t%s\n' "$name" "$result" >> "$results_dir/status.tsv"
        printf 'FAIL: %s (ver %s/%s.log)\n' "$name" "$results_dir" "$name"
        tail -n 12 "$results_dir/$name.log"
    fi
}

block_check() {
    blocked=$((blocked + 1))
    printf '%s\tBLOCKED\t-\n' "$1" >> "$results_dir/status.tsv"
    printf 'BLOCKED: %s: %s\n' "$1" "$2"
}

printf 'Resultados: %s\n' "$results_dir"
java -version > "$results_dir/java.log" 2>&1

if [[ "$selection" == all || "$selection" == backend ]]; then
# Check the Docker server, not merely whether the CLI is installed.
if command -v docker >/dev/null && timeout --foreground --kill-after=30s 20 docker info --format '{{.ServerVersion}}' > "$results_dir/docker.log" 2>&1; then
    run_check backend "$backend_dir" timeout --foreground --kill-after=30s 1200 bash ./mvnw -B clean -Ppostgres-it verify
else
    block_check backend-integration 'Docker no responde o el usuario no tiene acceso; detalle en docker.log'
    run_check backend-unit "$backend_dir" timeout --foreground --kill-after=30s 600 bash ./mvnw -B clean test
fi

fi

if [[ "$selection" == all || "$selection" == sql ]]; then
python_bin="$(command -v python3 || command -v python || true)"
if [[ -n "$python_bin" ]] && command -v postgres >/dev/null && command -v initdb >/dev/null; then
    run_check sql "$backend_dir" timeout --foreground --kill-after=30s 300 "$python_bin" -B -m unittest discover -s tools/tests -p test_push_migration.py -v
else
    block_check sql 'Se requieren Python, postgres e initdb en PATH'
fi

fi

if [[ "$selection" == all || "$selection" == android ]]; then
if [[ -d "$mobile_dir" ]]; then
    run_check android "$mobile_dir" timeout --foreground --kill-after=30s 1200 bash ./gradlew --no-daemon --info --console=plain testDebugUnitTest lintDebug assembleDebug
    if [[ -f "$mobile_dir/app/google-services.json" ]]; then
        printf 'Configuracion Firebase presente durante esta ejecucion; consultar status.tsv para el resultado.\n' > "$results_dir/firebase-config.txt"
    else
        printf 'Sin google-services.json: esta ejecucion solo valida debug con push deshabilitado. Repetir despues de configurar Firebase.\n' > "$results_dir/firebase-config.txt"
    fi
else
    block_check android "No existe $mobile_dir"
fi

fi

printf '\n'
cat "$results_dir/status.tsv"
printf '\nLogs: %s\n' "$results_dir"
printf 'No se enviaron mensajes FCM ni se aplicaron migraciones a la base de la aplicacion.\n'
if ((failed > 0 || blocked > 0)); then
    exit 1
fi
