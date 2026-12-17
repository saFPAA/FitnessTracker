#!/usr/bin/env bash
# Создаёт настройки при первом запуске. --mail меняет только пароль SMTP.
set -euo pipefail
cd "$(dirname "$0")"
umask 077

if (( $# > 1 )) || [[ $# == 1 && $1 != --mail ]]; then
    echo 'Использование: bash setup.sh [--mail]' >&2
    exit 2
fi

tmp=''
trap 'if [[ -n $tmp ]]; then rm -f -- "$tmp"; fi' EXIT

if [[ ! -e .env ]]; then
    tmp=$(mktemp .env.XXXXXX)
    {
        cat <<'ENV'
APP_IMAGE=fitness-tracker:initial
APP_PORT=8080
DB_NAME=fitness_db
DEMO_ENABLED=false
DEMO_TTL_HOURS=24
DEMO_CLEANUP_INTERVAL=PT1H
ENV
        printf 'POSTGRES_PASSWORD='; openssl rand -hex 32
        printf 'DB_PASSWORD='; openssl rand -hex 32
        printf 'JWT_SECRET='; openssl rand -hex 64
        printf 'MAIL_OUTBOX_SECRET='; openssl rand -hex 32
        printf 'MAIL_OUTBOX_SALT='; openssl rand -hex 16
    } > "$tmp"
    mv -n -- "$tmp" .env
fi

if [[ ! -e smtp.env || ${1:-} == --mail ]]; then
    IFS= read -r -s -p 'Пароль SMTP: ' password
    printf '\n'
    [[ -n $password ]] || { echo 'Пустой пароль SMTP.' >&2; exit 1; }
    tmp=$(mktemp smtp.env.XXXXXX)
    printf 'MAIL_PASSWORD=%s\n' "$password" > "$tmp"
    unset password
    mv -- "$tmp" smtp.env
fi

chmod 600 .env smtp.env
docker compose config --quiet
echo 'Конфигурация проверена. Настройки деморежима находятся в .env.'
