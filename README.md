# Fitness Tracker


Java 21 - Spring Boot 4 - PostgreSQL - Redis - React - TypeScript - Docker Compose

[Смотреть видео](docs/video/fitness-tracker.mp4?raw=true)  | [Запустить локально](#быстрый-запуск) | [Архитектура](docs/architecture.md) | [Тесты](#тесты)

[![Смотреть запись экрана Fitness Tracker](docs/images/preview.png)](docs/video/fitness-tracker.mp4?raw=true)

[MP4 без звука](docs/video/fitness-tracker.mp4) | [Сайт с обычным входом](https://trackyourfitness.online/login)

## Как попробовать без регистрации

После [локального запуска](#быстрый-запуск) откройте страницу входа и нажмите **«Попробовать демо»**. На сутки у вас будет свой дневник с тренировками за четыре недели.

1. В тренировке «Верх тела» откройте «Жим стоя» → «Техника выполнения». Здесь встроен плеер YouTube.
2. Увеличьте вес с 37,5 до 40 кг и запишите подход. Дневник отметит новый рекорд.
3. Перейдите в «Упражнения» → «Грудь» → «Жим лёжа». В истории видно, как рабочий вес вырос с 60 до 70 кг.

## Интерфейс

| Сегодня | Тренировка | История |
|:---:|:---:|:---:|
| [<img src="docs/images/home.png" alt="Активность за неделю" width="252">](docs/images/home.png) | [<img src="docs/images/workout.png" alt="Подходы в жиме лёжа" width="252">](docs/images/workout.png) | [<img src="docs/images/history.png" alt="Поиск тренировок по названию и дате" width="252">](docs/images/history.png) |
| **Упражнения** | **Техника** | **Прогресс** |
| [<img src="docs/images/exercises.png" alt="Фильтр по группам мышц" width="252">](docs/images/exercises.png) | [<img src="docs/images/video.png" alt="Видео с техникой жима стоя" width="252">](docs/images/video.png) | [<img src="docs/images/progress.png" alt="Результаты жима лёжа по датам" width="252">](docs/images/progress.png) |

Дневник можно установить на телефон как PWA. Если тренируетесь по одной программе, нажмите «Повторить эту тренировку». Приложение перенесёт на сегодня только список упражнений и их порядок.

### Если в зале пропала связь

В открытой тренировке можно продолжать записывать подходы. На примере ниже у второго подхода (7 × 40 кг) появляется пометка «Ждёт отправки». Когда связь возвращается, дневник сам отправляет запись на сервер.

![Запись подхода без сети и синхронизация после подключения](docs/images/offline-sync.gif)

Для входа и создания тренировки нужен доступ к серверу, для видео к YouTube.

## Быстрый запуск

Понадобятся Git, Docker с Compose, Bash и OpenSSL.

```bash
git clone https://github.com/saFPAA/Fitness.Tracker.git
cd Fitness.Tracker
```

Этот блок создаст `.env` при первом запуске. Если файл уже есть, проверьте в нём две настройки. За демо отвечает `DEMO_ENABLED=true`, за отправку писем — `MAIL_OUTBOX_WORKER_ENABLED=true`.

```bash
if [ ! -e .env ]; then
  (
    set -e
    umask 077
    cat > .env <<ENV
DB_URL=jdbc:postgresql://db:5432/fitness_db
DB_USERNAME=fitness
DB_PASSWORD=$(openssl rand -hex 32)
JWT_SECRET=$(openssl rand -hex 64)
MAIL_OUTBOX_SECRET=$(openssl rand -hex 32)
MAIL_OUTBOX_SALT=$(openssl rand -hex 16)
MAIL_OUTBOX_WORKER_ENABLED=true
DEMO_ENABLED=true
ENV
  )
fi

docker compose up -d --build
```

После запуска откройте приложение. Если выберете обычную регистрацию, письмо с шестизначным кодом найдёте в [Mailpit](http://localhost:8025).

- `docker compose logs -f app` - посмотреть логи приложения.
- `docker compose down` - остановить сервисы с сохранением данных PostgreSQL.

<details>
<summary>Как запустить Spring Boot и Vite отдельно</summary>

Нужны JDK 21, Maven, Node.js 22.12+ и локальный `.env` из примера выше.

В первом терминале из корня проекта запустите базу, Redis, Mailpit и бэкенд.

```bash
docker compose stop app
docker compose up -d --wait db redis mailpit
(
  set -a
  . ./.env
  set +a
  export DB_URL=jdbc:postgresql://127.0.0.1:5433/fitness_db
  export REDIS_HOST=127.0.0.1 REDIS_PORT=6379
  export MAIL_HOST=127.0.0.1 MAIL_PORT=1025 MAIL_FROM=no-reply@fitness.test
  export MAIL_SMTP_AUTH=false MAIL_SSL_ENABLED=false MAIL_STARTTLS_ENABLED=false
  export FRONTEND_BASE_URL=http://localhost:5173
  mvn spring-boot:run -Dspring-boot.run.profiles=dev
)
```

Во втором терминале запустите фронтенд.

```bash
cd frontend
npm ci
npm run dev
```

[Vite](http://localhost:5173) перенаправляет запросы к `/api` на порт 8080. В профиле `dev` доступны [Swagger UI](http://localhost:8080/swagger-ui.html) и [OpenAPI](http://localhost:8080/v3/api-docs).

</details>

## REST API

Войти в демо можно и через API.

```bash
curl -fsS -X POST http://localhost:8080/api/auth/demo
```

Сервер вернёт `accessToken` и `refreshToken`. Для защищённых запросов нужен заголовок `Authorization: Bearer <accessToken>`.





| Действие | Запрос |
|---|---|
| Зарегистрироваться и подтвердить почту | `POST /api/auth/register`, `POST /api/auth/verify-email-code` |
| Войти, обновить сессию, выйти | `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout` |
| Посмотреть профиль или сменить пароль | `GET /api/user/{id}`, `PATCH /api/user/me/password` |
| Найти упражнение | `GET /api/exercise`, `GET /api/exercise/search` |
| Создать или открыть тренировку | `POST /api/workout`, `GET /api/workout/{id}` |
| Посмотреть историю | `GET /api/workout/user/{userId}` |
| Добавить упражнение или получить список | `POST /api/workout-exercise`, `GET /api/workout-exercise/workout/{workoutId}` |
| Записать или посмотреть подходы | `POST /api/workout-set`, `GET /api/workout-set/workout-exercise/{workoutExerciseId}` |
| Посмотреть прогресс | `GET /api/progress?userId=…&exerciseId=…` |



## Тесты

Понадобятся JDK 21, Maven, Node.js 22.12+ и Docker. Интеграционные тесты запускают PostgreSQL и Redis через Testcontainers.

```bash
mvn -B verify
(cd frontend && npm ci && npm test && npm run build)
```

В тестах демо можно посмотреть, как проверяется изоляция дневников. В тестах очереди есть пример, когда сервер сохранил подход, а ответ потерялся.

GitHub Actions запускает тесты, собирает фронтенд и проверяет скрипты деплоя и настройки Docker Compose.

[Как устроено приложение](docs/architecture.md) | [Как развернуть его на сервере](deploy/README.md)
