#!/usr/bin/env bash
# Необязательное обновление из GHCR. Файл registry содержит имя образа без тега.
set -euo pipefail
cd "$(dirname "$0")"
umask 077

exec 9>.update.lock
flock -n 9 || exit 0
repo=$(cat registry)
[[ $repo =~ ^ghcr\.io/[a-z0-9._-]+/[a-z0-9._-]+$ ]] || {
    echo 'Ожидается ghcr.io/owner/repository в файле registry.' >&2
    exit 1
}

docker pull "$repo:production"
image=$(docker image inspect "$repo:production" --format '{{range .RepoDigests}}{{println .}}{{end}}' |
    awk -v prefix="$repo@" 'index($0, prefix) == 1 {print; exit}')
[[ -n $image ]] || { echo 'Не удалось определить digest образа.' >&2; exit 1; }

if ! grep -Fxq "APP_IMAGE=$image" .env; then
    bash release.sh "$image"
fi
