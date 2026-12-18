#!/usr/bin/env bash
set +x
set -euo pipefail

die() { printf '%s\n' "$*" >&2; exit 1; }

case "${1:-}" in
    deploy) [[ $# -le 2 ]] || die "Usage: $0 deploy [env-file]" ;;
    rollback) [[ $# -eq 1 ]] || die "Usage: $0 rollback" ;;
    *) die "Usage: $0 {deploy [env-file]|rollback}" ;;
esac

root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
env_file=${2:-"$root/.env"}
active=spring4aws
previous=spring4aws-previous
pending=spring4aws-pending
image=spring4aws:1.0.0

# Serialize operations from this checkout on the EC2 host.
exec 9<"$root/scripts/production.sh"
flock -n 9 || die "Another production operation is in progress."

exists() { docker container inspect --format '{{.Id}}' "$1" >/dev/null 2>&1; }

wait_healthy() {
    local status deadline=$((SECONDS + 180))
    while (( SECONDS < deadline )); do
        status=$(docker container inspect --format \
            '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}}' "$1") || return 1
        case "$status" in
            'running healthy') return 0 ;;
            'running starting') sleep 2 ;;
            *) return 1 ;;
        esac
    done
    return 1
}

docker info >/dev/null
! exists "$pending" || die "Interrupted switch detected. Inspect $active, $previous and $pending before retrying."

if [[ $1 == deploy ]]; then
    [[ -f $env_file && ! -L $env_file ]] || die "Provide a regular env file."
    [[ $(stat -c '%a:%u' -- "$env_file") == "600:$EUID" ]] ||
        die "The env file must be owned by the current user and have mode 600."

    # Read only launch metadata. Docker loads the file contents directly.
    region=ap-northeast-2
    jwt_present=false
    while IFS= read -r line || [[ -n $line ]]; do
        line=${line%$'\r'}
        line=${line#"${line%%[![:space:]]*}"}
        case "$line" in
            ''|\#*) ;;
            AWS_REGION=*) region=${line#*=} ;;
            AWS_ACCESS_KEY_ID=*|AWS_SECRET_ACCESS_KEY=*|AWS_SESSION_TOKEN=*|AWS_SECURITY_TOKEN=*|AWS_PROFILE=*|AWS_SHARED_CREDENTIALS_FILE=*|AWS_CONFIG_FILE=*)
                die "Use the EC2 instance role for AWS credentials." ;;
            JWT_SECRET=|JWT_SECRET=REPLACE_WITH_*) jwt_present=false ;;
            JWT_SECRET=*) jwt_present=true ;;
            *=*) ;;
            *) die "Use explicit KEY=value entries in the env file." ;;
        esac
    done < "$env_file"
    unset line
    [[ $region =~ ^[a-z0-9-]+$ ]] || die "Invalid AWS region."
    [[ $jwt_present == true ]] || die "Set JWT_SECRET in the env file."
    docker build --build-arg "SKIP_TESTS=${SKIP_TESTS:-false}" --tag "$image" "$root"
else
    exists "$previous" || die "No previous container is available."
    exists "$active" || die "The active container is missing."
fi

recover() {
    local status=$?
    trap - EXIT
    trap '' INT TERM
    set +e
    if (( status != 0 )); then
        if [[ $1 == rollback ]] && ! exists "$previous" && exists "$active"; then
            docker stop "$active" >/dev/null
            docker rename "$active" "$previous"
        elif [[ $1 == deploy ]] && { exists "$pending" || [[ $had_active == false ]]; }; then
            if exists "$active"; then docker rm -f "$active" >/dev/null; fi
        fi
        if exists "$pending"; then
            if docker rename "$pending" "$active" && docker start "$active" >/dev/null &&
                wait_healthy "$active"; then
                printf 'Restored %s.\n' "$active" >&2
            else
                printf 'Automatic recovery failed. Inspect %s and %s.\n' "$active" "$pending" >&2
            fi
        elif [[ $had_active == true ]] && exists "$active"; then
            docker start "$active" >/dev/null
        fi
    fi
    exit "$status"
}

had_active=false
if exists "$active"; then had_active=true; fi
trap 'recover "$1"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
if [[ $had_active == true ]]; then
    docker rename "$active" "$pending"
    docker stop --time 30 "$pending" >/dev/null
fi

if [[ $1 == deploy ]]; then
    docker run -d --name "$active" --restart unless-stopped \
        --stop-timeout 30 --env-file "$env_file" \
        --env SPRING_PROFILES_ACTIVE=prod --env SERVER_PORT=8080 \
        --env AUTH_COOKIE_SECURE=true --env "AWS_REGION=$region" \
        --log-driver awslogs --log-opt "awslogs-region=$region" \
        --log-opt awslogs-group=/spring4aws/prod/app \
        --log-opt awslogs-create-group=true --log-opt 'tag={{.Name}}/{{.ID}}' \
        --log-opt mode=non-blocking --log-opt max-buffer-size=4m \
        --publish 8080:8080 "$image" >/dev/null
else
    docker rename "$previous" "$active"
    docker start "$active" >/dev/null
fi

wait_healthy "$active" || die "Container failed its health check."
if exists "$pending"; then
    if exists "$previous"; then docker rm "$previous" >/dev/null; fi
    docker rename "$pending" "$previous"
fi
trap - EXIT INT TERM
printf '%s is healthy.\n' "$active"
