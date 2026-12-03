# Банковский сервис переводов

Сервис переводов между пользователями с веб-интерфейсом: профиль, контакты и поиск.

## Требования

- Docker Engine или Docker Desktop с Docker Compose v2.
- JDK 11 и Docker для запуска тестов.
- Свободные порты `8080`, `5432` и `6379`.

## Запуск

```bash
docker compose up --build
```

- Интерфейс: <http://localhost:8080/>
- Swagger UI: <http://localhost:8080/swagger-ui.html>

## Тестовые пользователи

Пароль у всех пользователей: `Password123!`.

| Имя | Email | Телефон | Пароль |
|-----|-------|---------|--------|
| Alice Ivanova | `alice@example.com` | `79001112233` | `Password123!` |
| Bob Petrov | `bob@example.com` | `79002223344` | `Password123!` |
| Carol Smirnova | `carol@example.com` | `79003334455` | `Password123!` |
| Dave Kuznetsov | `dave@example.com` | `79004445566` | `Password123!` |

## Тесты

```bash
./mvnw verify
```

## Остановка и сброс

```bash
docker compose down       # остановить, сохранить данные
docker compose down -v    # остановить и удалить все данные
```

## Другой порт

```bash
SERVER_PORT=8081 docker compose up --build
```

Интерфейс будет доступен по адресу <http://localhost:8081/>.
