# Развёртывание Fitness Tracker

На сервере работают три сервиса из [compose.yaml](compose.yaml). Nginx принимает HTTPS и передаёт запросы Spring Boot на `127.0.0.1:8080`. Приложение раздаёт React и REST API. PostgreSQL хранит данные в томе `pgdata`, Redis обслуживает лимиты запросов. Порты базы и Redis доступны внутри сети Compose.

Для локальной разработки используйте [инструкцию в корне проекта](../README.md#локальный-запуск).

## Подготовка сервера

Понадобятся Linux, Bash, Docker с плагином Compose, OpenSSL, curl, flock и Nginx. Compose должен поддерживать `env_file.format: raw` и `up --wait`. На рабочей машине нужны Git, Docker, SSH и gzip. При ручной сборке архитектуры рабочей машины и сервера должны совпадать.

В примерах `fitness-vps` — SSH-алиас пользователя с доступом к sudo. Каталог приложения на сервере — `/opt/fitness`. Конфигурация и образ передаются отдельно.

**На рабочей машине** откройте корень репозитория и передайте файлы по SSH.

```bash
ssh fitness-vps 'mkdir -p -m 700 ~/fitness-setup'
scp deploy/{compose.yaml,init-db.sh,setup.sh,release.sh,backup.sh,update.sh,nginx-http.conf,nginx-https.conf} fitness-vps:fitness-setup/
```

**На сервере** установите файлы. При первом запуске скрипт запросит пароль SMTP.

```bash
cd ~/fitness-setup
sudo install -d -m 700 /opt/fitness
sudo install -m 644 compose.yaml nginx-{http,https}.conf /opt/fitness/
sudo install -m 755 init-db.sh setup.sh release.sh backup.sh update.sh /opt/fitness/
sudo bash /opt/fitness/setup.sh
```

[setup.sh](setup.sh) создаёт `.env` со случайными паролями PostgreSQL и ключами приложения. Пароль SMTP хранится в `smtp.env` отдельно, чтобы Compose передавал специальные символы без подстановки. Оба файла получают права `600`. Повторный запуск сохраняет существующие значения. Для замены пароля SMTP используйте `sudo bash /opt/fitness/setup.sh --mail`.

## Настройки и деморежим

Откройте `sudoedit /opt/fitness/.env`. Для доступа к демо в один клик задайте следующие значения. В существующем файле обновите строки по имени ключа, избегая дубликатов.

```dotenv
DEMO_ENABLED=true
DEMO_TTL_HOURS=24
DEMO_CLEANUP_INTERVAL=PT1H
```

По умолчанию деморежим выключен. При включении каждый вход создаёт отдельный дневник. Лимит по умолчанию — пять входов с одного IP за час. После истечения срока сервер блокирует доступ, а планировщик удаляет просроченные аккаунты при следующем запуске.

| Параметр | Когда менять |
| --- | --- |
| `FRONTEND_BASE_URL` | При смене публичного адреса. Базовое значение — `https://trackyourfitness.online`. |
| `APP_PORT` | При занятом порте 8080. Замените и порт в `proxy_pass` в конфигурации Nginx. |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_FROM` | При смене почтового сервиса или адреса отправителя. По умолчанию используется ящик проекта и порт 465. |
| `MAIL_SSL_ENABLED`, `MAIL_STARTTLS_ENABLED` | Для SMTP через TLS на порте 465 заданы `true` и `false`. Для STARTTLS обычно нужны `false` и `true`. |
| `DB_NAME` | При переключении на восстановленную базу. [init-db.sh](init-db.sh) создаёт `fitness_db` только при первом запуске на пустом томе. |
| `APP_IMAGE` | Обновляет [release.sh](release.sh) после успешной проверки. Начальное значение `fitness-tracker:initial` служит меткой до первого релиза. |

При обновлении действующего сервера сохраните его `.env` и `smtp.env`. Замена `DB_PASSWORD` в файле сама по себе не изменит пароль существующей роли PostgreSQL. Храните резервные копии настроек и базы в защищённом хранилище вне VPS.

## Выпуск версии

**На рабочей машине** запустите сборку после успешной проверки коммита в CI.

```bash
bash deploy/upload.sh
```

[upload.sh](upload.sh) собирает приложение из `HEAD`, помечает образ полным хешем коммита и загружает архив `~/fitness.tar.gz` по SSH. Скрипт останавливается при незакоммиченных изменениях исходников. При изменении файлов `deploy/` повторите отдельно установку конфигурации из первого раздела.

| Вариант | Команда |
| --- | --- |
| Другой SSH-алиас | `DEPLOY_HOST=my-server bash deploy/upload.sh` |
| Только сборка | `BUILD_ONLY=1 bash deploy/upload.sh` |
| Сборка без загрузки зависимостей | `bash deploy/upload.sh --offline` |

Для последнего варианта нужны локальные JDK 21, Maven, Node.js 22, заполненные кеши Maven и npm и образ `eclipse-temurin:21-jre-alpine`.

**На сервере** перейдите в домашний каталог пользователя, принявшего архив. Выполните команду, которую напечатал `upload.sh`. Она загрузит образ в Docker и вызовет `release.sh` с точным тегом коммита.

Если образ уже загружен, можно запустить релиз вручную. Выберите один из этих двух способов.

```bash
sudo -i
cd /opt/fitness
docker compose config --quiet
read -r -p 'Тег образа или digest из GHCR: ' image
bash release.sh "$image"
docker compose ps
```

Скрипт дожидается готовности PostgreSQL и Redis. Перед сменой рабочей версии он создаёт дамп, затем запускает приложение. Во время перезапуска возможен короткий перерыв. Flyway применяет миграции при старте.

В течение трёх минут скрипт ждёт `200` на `/login` и `401` на `/api/exercise` без токена. Порт определяется через Compose. После успешной смены образа предыдущая версия сохраняется в `previous-image`, новая — в `.env`.

Если изменились только настройки, повторите запуск текущего образа из `/opt/fitness` под root.

```bash
bash release.sh "$(sed -n 's/^APP_IMAGE=//p' .env)"
```

## HTTPS и приёмка

Примеры [HTTP](nginx-http.conf) и [HTTPS](nginx-https.conf) рассчитаны на `trackyourfitness.online` и `www.trackyourfitness.online`. Для другого домена замените имена и пути к сертификату в обоих файлах, проверьте DNS и `FRONTEND_BASE_URL`. При смене порта приложения согласуйте его с Nginx.

На сервере с Nginx, подключающим `/etc/nginx/conf.d/*.conf`, выполните под root следующие команды. Для первого выпуска сертификата через Certbot оба имени должны указывать на сервер, а порт 80 должен быть доступен извне.

```bash
cd /opt/fitness
install -d -m 755 /var/www/fitness-acme
install -m 644 nginx-http.conf /etc/nginx/conf.d/fitness-http.conf
nginx -t && systemctl reload nginx

certbot certonly --webroot -w /var/www/fitness-acme \
  -d trackyourfitness.online -d www.trackyourfitness.online

install -m 644 nginx-https.conf /etc/nginx/conf.d/fitness-https.conf
nginx -t && systemctl reload nginx
```

При наличии сертификата используйте его действительные пути. Проверьте автоматическое продление и перезагрузку Nginx после обновления сертификата. Изменения в `/opt/fitness/nginx-*.conf` вступают в силу после копирования в конфигурацию Nginx и её перезагрузки.

1. Откройте `/login` по HTTPS в приватном окне. При включённом демо нажмите **«Попробовать демо»**, запишите подход, обновите страницу и выйдите из профиля.
2. Проверьте обычную регистрацию и доставку кода на тестовый почтовый адрес.
3. Откройте тренировку по прямой ссылке. После обновления страницы должны сохраниться и маршрут, и результат.

## Диагностика и откат

Команды ниже выполняются под root из `/opt/fitness`. При сбое сначала проверьте состояние контейнеров и применённые миграции.

```bash
docker compose ps --all
docker compose logs --tail=100 app
db=$(sed -n 's/^DB_NAME=//p' .env)
docker compose exec -T db psql -U fitness -d "$db" \
  -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank'
```

| Симптом | Что проверить |
| --- | --- |
| Нет кнопки демо | Версию образа и обновление PWA. Сравните с приватным окном. |
| Демовход возвращает `403` | Значение `DEMO_ENABLED` в `.env` и в контейнере через `docker compose exec -T app printenv DEMO_ENABLED`. |
| `429` или `503` при демовходе | Для `429` дождитесь срока из `Retry-After`. Для `503` проверьте `docker compose exec -T redis redis-cli ping`. |
| `502` от Nginx | Статус приложения, `docker compose port app 8080` и адрес `proxy_pass`. |

**Смена образа не отменяет миграции Flyway.** Сначала приостановите автоматические обновления, если они настроены, и убедитесь в совместимости схемы с выбранной версией. Нужный образ должен быть доступен на сервере.

- Если релиз не прошёл проверку, контейнер может по-прежнему запускать сбойную версию. В `.env` остаётся последняя проверенная. Для её повторного запуска используйте команду применения настроек выше. При первом неудачном запуске исправьте причину и повторите релиз с явным тегом.
- Если требуется отменить уже успешный релиз, выполните `bash release.sh "$(cat previous-image)"`.

## Резервные копии

Запускайте `bash /opt/fitness/backup.sh` регулярно, например из cron. Скрипт пишет дамп текущей базы в `backups/`, проверяет оглавление через `pg_restore --list` и после успеха удаляет локальные копии старше 14 дней. Для проверки восстановления используйте отдельную базу.

```bash
cd /opt/fitness
(
  set -e
  dump=$(bash backup.sh)
  restore_db="fitness_restore_$(date -u +%Y%m%d%H%M%S)"
  printf 'Проверочная база %s\n' "$restore_db"
  docker compose exec -T db createdb -U postgres -O fitness "$restore_db"
  docker compose exec -T db pg_restore -U fitness -d "$restore_db" \
    --no-owner --no-acl --exit-on-error < "$dump"
  docker compose exec -T db psql -U fitness -d "$restore_db" \
    -c 'SELECT count(*) FROM workouts'
)
```

Проверочная база останется на диске. Приложение продолжит работать с исходной базой. Для аварийного восстановления выберите нужный дамп, проверьте данные в отдельной базе, остановите запись и сохраните текущую базу. Затем измените `DB_NAME` и перезапустите приложение с совместимым образом. Сохраните исходную базу до окончания проверки.

## Необязательная публикация через GHCR

[publish.job](publish.job) — шаблон задания для раздела `jobs` в [CI](../.github/workflows/ci.yml). По умолчанию автоматическая публикация отключена. После подключения шаблона успешная проверка push в `main` запускает сборку образа с тегом коммита. Тег `production` обновляется, если коммит всё ещё является вершиной `main`.

Для автоматических обновлений запишите на сервере в `/opt/fitness/registry` одну строку вида `ghcr.io/owner/repository` без тега. Для закрытого пакета настройте доступ Docker на чтение под пользователем, запускающим [update.sh](update.sh). Скрипт загружает `production`, определяет digest и вызывает `release.sh` при его изменении. Перед настройкой периодического запуска проверьте `bash /opt/fitness/update.sh` вручную.
