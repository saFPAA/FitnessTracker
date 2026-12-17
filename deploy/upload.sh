#!/usr/bin/env bash
# Собираем только исходники из HEAD. Скрипты и настройки VPS передаются отдельно.
set -euo pipefail
cd "$(dirname "$0")/.."

if (( $# > 1 )) || [[ $# == 1 && $1 != --offline ]]; then
    echo 'Использование: bash deploy/upload.sh [--offline]' >&2
    exit 2
fi
inputs=(Dockerfile .dockerignore pom.xml src frontend)
commit=$(git rev-parse HEAD)
changes=$(git status --porcelain --untracked-files=all -- "${inputs[@]}")
if [[ -n $changes ]]; then
    echo 'Есть несохранённые в Git изменения приложения. В сборку попадает только HEAD.' >&2
    exit 1
fi

image="fitness-tracker:$commit"
if [[ ${1:-} == --offline ]]; then
    work=$(mktemp -d)
    trap 'rm -rf -- "$work"' EXIT
    git archive "$commit" "${inputs[@]}" | tar -x -C "$work"
    (
        cd "$work"
        (cd frontend && npm ci --offline && npm run build)
        mkdir -p src/main/resources/static
        cp -a frontend/dist/. src/main/resources/static/
        mvn -o -B -DskipTests package
        mkdir runtime
        cp target/*.jar runtime/app.jar
        sed -n '/^FROM eclipse-temurin:21-jre-alpine/,$p' Dockerfile |
            sed 's|^COPY --from=build .*|COPY app.jar app.jar|' > runtime/Dockerfile
        docker build --pull=false --network none -t "$image" runtime
    )
else
    git archive "$commit" "${inputs[@]}" | docker build -t "$image" -
fi

echo "$image"
if [[ ${BUILD_ONLY:-0} == 1 ]]; then exit 0; fi

host=${DEPLOY_HOST:-fitness-vps}
part="fitness-$commit.tar.gz.part"
docker save "$image" | gzip -1 | ssh -- "$host" "umask 077 && cat > $part"
ssh -- "$host" "gzip -t $part && mv -- $part fitness.tar.gz"
printf 'На сервере выполните из домашнего каталога пользователя загрузки:\n'
printf 'sudo docker load -i fitness.tar.gz && sudo bash /opt/fitness/release.sh %s\n' "$image"
