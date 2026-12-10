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

compose=(docker compose --env-file "$env_file" -f "$root/docker-compose.yml")

case "$action" in
    deploy|redeploy)
        if ! command -v ip >/dev/null 2>&1; then
            printf 'The ip command is required to validate the LAN interface address.\n' >&2
            exit 1
        fi
        if [[ -z "${LAN_IP:-}" ]]; then
            LAN_IP="$(ip -4 route get 1.1.1.1 2>/dev/null | awk '{for (i=1; i<=NF; i++) if ($i == "src") {print $(i+1); exit}}')"
        fi
        if [[ -z "${LAN_IP:-}" ]]; then
            printf 'Could not detect the LAN IPv4 address. Retry with LAN_IP=<address> %s %s.\n' "$0" "$action" >&2
            exit 1
        fi
        if ! ip -4 -o address show scope global |
            awk -v address="$LAN_IP" '{split($4, cidr, "/"); if (cidr[1] == address) found = 1} END {exit !found}'; then
            printf 'LAN_IP=%s is not assigned to a global IPv4 interface on this computer.\n' "$LAN_IP" >&2
            exit 1
        fi
        export INVESTIZE_CORS_ALLOWED_ORIGINS="http://${LAN_IP}:3000,http://localhost:3000,http://127.0.0.1:3000"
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
