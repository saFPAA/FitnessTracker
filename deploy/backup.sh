#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
umask 077

db=$(sed -n 's/^DB_NAME=//p' .env)
[[ $db =~ ^[a-z][a-z0-9_]*$ ]] || { echo 'Проверьте DB_NAME в .env.' >&2; exit 1; }

mkdir -p backups
file="backups/fitness-$(date -u +%Y%m%d-%H%M%S)-$$.dump"
trap 'rm -f -- "$file.part"' EXIT
docker compose exec -T db pg_dump -U fitness -d "$db" -Fc --no-owner --no-acl > "$file.part"
docker compose exec -T db pg_restore --list < "$file.part" > /dev/null
mv -- "$file.part" "$file"
printf '%s\n' "$file"

# Очищаем старые копии только после успешного создания новой.
find backups -type f -name 'fitness-*.dump' -mtime +13 -delete
