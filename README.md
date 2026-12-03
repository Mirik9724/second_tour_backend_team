# Командный backend «Заявки на пропуск»

REST API для заявок сотрудников на посещение организации гостем. Сотрудник создаёт и просматривает свои заявки, а охрана принимает решение через служебный API. Полная формулировка задания приведена в [`TASK.md`](TASK.md).

Проект использует Kotlin, Spring Boot, Spring Data JPA, Liquibase и PostgreSQL. Схема и учебные данные загружаются миграциями Liquibase. Для локального запуска нужны JDK 17, Docker с Docker Compose и доступ к Maven Central и Docker Hub при первой сборке. Gradle Wrapper уже включён.

## Запуск

Все команды выполняйте из каталога проекта. Docker Compose запускает PostgreSQL на `127.0.0.1:5435` с базой `nto_team` и локальными реквизитами `nto`/`nto`. При необходимости задайте свои параметры подключения через `DB_URL`, `DB_USER` и `DB_PASSWORD`. Переменная `ADMIN_KEY` задаёт ключ служебного API; укажите собственное локальное значение.

```bash
docker compose -p nto_team_local -f compose.yml up -d --wait
export DB_URL=jdbc:postgresql://127.0.0.1:5435/nto_team
export DB_USER=nto
export DB_PASSWORD=nto
export ADMIN_KEY=local-admin-key
./gradlew bootRun
```

Приложение будет доступно на `http://localhost:8080`. Другой HTTP-порт можно задать переменной `SERVER_PORT`.

API реализован полностью: пользовательские методы `/api/{code}/...`, служебный метод охраны
`PATCH /api/admin/requests/{id}` с заголовком `X-Admin-Key`, единые форматы ошибок
(`{"error":"..."}` и `{"errors":{"поле":"..."}}`) и статусы `200`, `201`, `400`, `401`, `403`, `404`, `409`.
Формат обмена — JSON в UTF-8, даты — `yyyy-MM-dd'T'HH:mm:ss` без смещения (зона `Europe/Moscow`).

## Проверки

Модульные тесты (не требуют БД) проверяют нормализацию, разбор дат, накопление ошибок полей,
переходы статусов, дубликаты и отметки времени:

```bash
./gradlew test
```

Живая проверка HTTP-контракта — запускается при поднятом сервере, данные каждого прогона уникальны,
поэтому скрипт можно выполнять повторно:

```bash
powershell -ExecutionPolicy Bypass -File scripts/contract-check.ps1 -BaseUrl http://localhost:8080 -AdminKey local-admin-key
```

Остановить PostgreSQL:

```bash
docker compose -p nto_team_local -f compose.yml down
```

Команда `down` сохраняет данные в Docker-томе. Не добавляйте `-v`, если хотите сохранить их.
