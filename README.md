# Fitness Tracker

Дневник силовых тренировок для телефона и компьютера. Во время тренировки можно записывать вес и повторы, смотреть технику упражнения и сверяться с прошлым результатом. Приложение устанавливается как PWA.

**[Открыть приложение](https://trackyourfitness.online/login)** · [Локальный запуск](#локальный-запуск) · [Развёртывание на сервере](deploy/README.md)

## Демо за минуту

На странице входа нажмите **«Попробовать демо»**. Откроется личный тренировочный дневник без регистрации, почты и кода подтверждения. Если кнопки ещё нет на сайте, [запустите демо локально](#локальный-запуск).

1. Откройте тренировку **«Верх тела»**. В карточке **«Жим стоя»** нажмите **«Техника выполнения»**, чтобы посмотреть видео, оставаясь в дневнике.
2. Измените вес или число повторов и запишите подход. После записи запустится таймер отдыха.
3. В разделе **«Упражнения»** выберите **«Жим лёжа»** и сравните результаты за несколько недель.

У каждого гостя свой дневник с 13 тренировками и 99 подходами. По умолчанию доступ действует 24 часа. После выхода следующий демовход создаст новый дневник.

## Как устроен проект

| Часть | Реализация |
| --- | --- |
| [Сервер](src/main/java/com/Author/Fitness) | Java 21, Spring Boot, Spring Security, Spring Data JPA, MapStruct |
| [Клиент](frontend/src) | React, TypeScript, Vite, Tailwind CSS, TanStack Query |
| [Данные](src/main/resources/db/migration) | PostgreSQL, миграции Flyway и начальный каталог упражнений |
| [Авторизация](src/main/java/com/Author/Fitness/Auth) | Подтверждение почты, JWT, ротация refresh-токенов, ограничения запросов через Redis |
| [Поставка](Dockerfile) | Docker собирает клиент и включает его в JAR. Spring Boot обслуживает интерфейс и REST API на одном адресе |

**Работа без связи.** Клиент сохраняет изменения подходов в [очереди пользователя](frontend/src/lib/offlineQueue.ts). Когда связь возвращается, [синхронизация](frontend/src/features/sync/flush.ts) отправляет их по порядку. Повторный запрос с тем же `requestId` и теми же данными возвращает созданный подход. При изменении данных сервер отвечает `409 Conflict`.

**Гостевой доступ.** [Сервис деморежима](src/main/java/com/Author/Fitness/Demo) создаёт временного пользователя с ролью `USER` и заполняет его дневник. Когда срок истекает, сервер отклоняет запросы, даже если плановая очистка ещё не удалила данные.

## Локальный запуск

Понадобятся Docker с Compose, Bash и OpenSSL. Выполните команды из корня проекта. Блок создаёт `.env` только при первом запуске. Для существующего файла проверьте наличие ключей `MAIL_OUTBOX_SECRET` и `MAIL_OUTBOX_SALT`, а также значения `DEMO_ENABLED=true` и `MAIL_OUTBOX_WORKER_ENABLED=true`.

```bash
if [ ! -e .env ]; then
  (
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
docker compose ps
```

Откройте [страницу входа](http://localhost:8080/login). Для проверки обычной регистрации письма с кодами попадают в [Mailpit](http://localhost:8025) при стандартных локальных настройках. Команда `docker compose down` останавливает сервисы, сохраняя том PostgreSQL.

### Отдельный запуск Spring Boot и React

Для разработки нужны JDK 21, Maven и Node.js 22.12+ из ветки 22.x. Подготовьте `.env` по примеру выше. В первом терминале запустите инфраструктуру и бэкенд.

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

Во втором терминале запустите клиент.

```bash
cd frontend
npm ci
npm run dev
```

[Vite](http://localhost:5173) проксирует запросы `/api/**` на порт 8080. В профиле `dev` доступны [Swagger UI](http://localhost:8080/swagger-ui.html) и [OpenAPI](http://localhost:8080/v3/api-docs).

## REST API

Для гостевой сессии отправьте `POST /api/auth/demo` без тела. Сервер вернёт `accessToken` и `refreshToken`. Обычная регистрация возвращает сообщение о подтверждении почты. После ввода кода выполните `POST /api/auth/login`.

Для защищённых маршрутов передавайте `Authorization: Bearer <accessToken>`. В Swagger UI в поле **Authorize** достаточно значения `accessToken`.

| Назначение | Маршруты |
| --- | --- |
| Вход и сессия | `POST /api/auth/demo`, `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout` |
| Регистрация | `POST /api/auth/register`, `POST /api/auth/verify-email-code` |
| Профиль | `GET /api/user/{id}`, `PATCH /api/user/me/password` |
| Каталог | `GET /api/exercise`, `GET /api/exercise/search` |
| Тренировки | `POST /api/workout`, `GET /api/workout/{id}`, `GET /api/workout/user/{userId}` |
| Упражнения тренировки | `POST /api/workout-exercise`, `GET /api/workout-exercise/workout/{workoutId}` |
| Подходы и прогресс | `POST /api/workout-set`, `GET /api/workout-set/workout-exercise/{workoutExerciseId}`, `GET /api/progress?userId=…&exerciseId=…` |

### Проверка повторной отправки подхода

Выберите упражнение из своей тренировки через `GET /api/workout-exercise/workout/{workoutId}`. Подставьте его `id` в `workoutExerciseId` и дважды отправьте одно и то же тело в `POST /api/workout-set`.

```json
{
  "workoutExerciseId": 42,
  "position": 1,
  "repsDone": 10,
  "weight": 60.25,
  "requestId": "5a70817a-1f14-4c30-83dc-cff270165cdd"
}
```

Оба ответа должны содержать одинаковый `id`. Для следующего самостоятельного подхода сгенерируйте новый UUID.

## Тесты и CI

```bash
mvn -B verify
(cd frontend && npm ci && npm test && npm run build)
```

Интеграционные тесты запускают PostgreSQL и Redis через Testcontainers. Нужен работающий Docker. [Тесты деморежима](src/test/java/com/Author/Fitness/Auth/DemoAuthIntegrationTest.java) проверяют изоляцию дневников, видео, лимиты и очистку учётных записей. [Клиентские тесты](frontend/src/__tests__) покрывают смену сессии и синхронизацию после потери связи.

[GitHub Actions](.github/workflows/ci.yml) проверяет бэкенд, клиент и конфигурацию развёртывания при push в `main` и `fresh-main`, а также при pull request в `main`. [Инструкция для сервера](deploy/README.md) описывает выпуск версии, проверку и восстановление из резервной копии.
