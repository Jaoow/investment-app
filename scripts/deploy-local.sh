#!/usr/bin/env bash
set -Eeuo pipefail

root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
env_file="$root/.env.local"
action="${1:-deploy}"

if [[ $# -gt 1 ]]; then
    printf 'Usage: %s [deploy|redeploy|status|down]\n' "$0" >&2
    exit 2
fi

if [[ ! -f "$env_file" ]]; then
    printf 'Missing %s. Create it from .env.example and set a secure JWT_SECRET_KEY.\n' "$env_file" >&2
    exit 1
fi

if ! grep -Eq '^JWT_SECRET_KEY=.+$' "$env_file" ||
    grep -Fxq 'JWT_SECRET_KEY=GENERATE_WITH_SETUP_LOCAL' "$env_file"; then
    printf 'Set a non-placeholder JWT_SECRET_KEY in .env.local before deploying.\n' >&2
    exit 1
fi

if command -v wsl >/dev/null 2>&1; then
    # Run inside WSL from the project dir so no Windows paths reach docker.
    wsl_dir="$root"
    if command -v cygpath >/dev/null 2>&1; then
        wsl_dir="$(cygpath -w "$root")"
    fi

    if [[ -z "${POSTGRES_HOST_PORT:-}" ]]; then
        POSTGRES_HOST_PORT="$(grep -E '^POSTGRES_HOST_PORT=' "$env_file" 2>/dev/null | cut -d= -f2- | tr -d '\r' || true)"
    fi
    if [[ -z "${POSTGRES_HOST_PORT:-}" ]]; then
        POSTGRES_HOST_PORT=5432
        if wsl ss -H -ltn 2>/dev/null | grep -Eq '[:.]5432[[:space:]]'; then
            POSTGRES_HOST_PORT=5433
        fi
    fi
    export POSTGRES_HOST_PORT
    export WSLENV="POSTGRES_HOST_PORT${WSLENV:+:$WSLENV}"
    compose=(wsl --cd "$wsl_dir" env COMPOSE_BAKE=false docker compose --env-file .env.local -f docker-compose.yml)
else
    compose=(docker compose --env-file "$env_file" -f "$root/docker-compose.yml")
fi

case "$action" in
    deploy|redeploy)
        if command -v ip >/dev/null 2>&1; then
            if [[ -z "${LAN_IP:-}" ]]; then
                LAN_IP="$(ip -4 route get 1.1.1.1 2>/dev/null | awk '{for (i=1; i<=NF; i++) if ($i == "src") {print $(i+1); exit}}')"
            fi
            valid=0
            if [[ -n "${LAN_IP:-}" ]] && ip -4 -o address show scope global |
                awk -v address="$LAN_IP" '{split($4, cidr, "/"); if (cidr[1] == address) found = 1} END {exit !found}'; then
                valid=1
            fi
        elif command -v powershell.exe >/dev/null 2>&1; then
            # Git Bash on Windows: the LAN address belongs to the Windows host.
            if [[ -z "${LAN_IP:-}" ]]; then
                LAN_IP="$(powershell.exe -NoProfile -Command "\$r = Get-NetRoute -DestinationPrefix 0.0.0.0/0 | Sort-Object RouteMetric | Select-Object -First 1; if (\$r) { (Get-NetIPAddress -AddressFamily IPv4 -InterfaceIndex \$r.InterfaceIndex | Select-Object -First 1).IPAddress }" 2>/dev/null | tr -d '\r')"
            fi
            valid=0
            if [[ "${LAN_IP:-}" =~ ^[0-9]+(\.[0-9]+){3}$ ]] &&
                powershell.exe -NoProfile -Command "if (Get-NetIPAddress -AddressFamily IPv4 -IPAddress '$LAN_IP' -ErrorAction SilentlyContinue) { exit 0 } else { exit 1 }" >/dev/null 2>&1; then
                valid=1
            fi
        else
            printf 'The ip command (or powershell.exe) is required to validate the LAN interface address.\n' >&2
            exit 1
        fi
        if [[ -z "${LAN_IP:-}" ]]; then
            printf 'Could not detect the LAN IPv4 address. Retry with LAN_IP=<address> %s %s.\n' "$0" "$action" >&2
            exit 1
        fi
        if [[ "$valid" -ne 1 ]]; then
            printf 'LAN_IP=%s is not assigned to an IPv4 interface on this computer.\n' "$LAN_IP" >&2
            exit 1
        fi
        export INVESTIZE_CORS_ALLOWED_ORIGINS="http://${LAN_IP}:3000,http://localhost:3000,http://127.0.0.1:3000"
        # Forward the variable into WSL.
        export WSLENV="INVESTIZE_CORS_ALLOWED_ORIGINS${WSLENV:+:$WSLENV}"
        cd "$root"
        "${compose[@]}" up --detach --build --remove-orphans --wait --wait-timeout 300
        printf '\nApp available on this network at: http://%s:3000\n' "$LAN_IP"
        printf 'Run again to rebuild/redeploy; stop the app with: %s down\n' "$0"
        ;;
    status)
        "${compose[@]}" ps
        ;;
    down)
        "${compose[@]}" down
        ;;
    *)
        printf 'Usage: %s [deploy|redeploy|status|down]\n' "$0" >&2
        exit 2
        ;;
esac
