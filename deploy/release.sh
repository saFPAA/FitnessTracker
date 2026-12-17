#!/usr/bin/env bash
# Образ уже должен быть загружен на сервер по тегу коммита или digest.
set -euo pipefail
cd "$(dirname "$0")"
umask 077

exec 8>.release.lock
flock -n 8 || { echo 'Другой релиз уже запущен.' >&2; exit 1; }

valid_image() {
    [[ $1 =~ ^fitness-tracker:[a-f0-9]{7,64}$ ||
       $1 =~ ^ghcr\.io/[a-z0-9._-]+/[a-z0-9._-]+@sha256:[a-f0-9]{64}$ ]]
}

image=${1:?Укажите образ приложения}
valid_image "$image" || { echo 'Неверный тег или digest образа.' >&2; exit 1; }
current=$(sed -n 's/^APP_IMAGE=//p' .env)
initial=fitness-tracker:initial
if [[ $current != "$initial" ]] && ! valid_image "$current"; then
    echo 'Проверьте APP_IMAGE в .env.' >&2
    exit 1
fi

# Временная подстановка действует только в этом процессе. Файл .env
# хранит последнюю проверенную версию, в том числе при ошибке миграции.
export APP_IMAGE="$image"
docker image inspect "$image" > /dev/null
docker compose config --quiet
docker compose up -d --wait --wait-timeout 150 db redis
if [[ $current != "$image" && $current != "$initial" ]]; then
    bash backup.sh
fi
docker compose up -d --no-deps app

ready() {
    local address page api
    address=$(docker compose port app 8080 2>/dev/null) || return 1
    [[ $address =~ ^127\.0\.0\.1:[0-9]+$ ]] || return 1
    page=$(curl --noproxy '*' -s --max-time 3 -o /dev/null -w '%{http_code}' "http://$address/login") || return 1
    [[ $page == 200 ]] || return 1
    api=$(curl --noproxy '*' -s --max-time 3 -o /dev/null -w '%{http_code}' "http://$address/api/exercise") || return 1
    [[ $api == 401 ]]
}

deadline=$((SECONDS + 180))
until ready; do
    if (( SECONDS >= deadline )); then
        echo 'Проверка релиза не прошла. APP_IMAGE в .env сохранён. Проверьте логи и миграции перед повтором или откатом.' >&2
        exit 1
    fi
    sleep 2
done

if [[ $current != "$image" ]]; then
    tmp=$(mktemp .env.XXXXXX)
    trap 'rm -f -- "$tmp"' EXIT
    sed "s|^APP_IMAGE=.*|APP_IMAGE=$image|" .env > "$tmp"
    if [[ $current != "$initial" ]]; then
        printf '%s\n' "$current" > previous-image
    fi
    mv -- "$tmp" .env
fi
printf 'OK %s\n' "$image"
