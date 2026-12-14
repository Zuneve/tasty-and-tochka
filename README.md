# Tasty and Tochka

Учебный backend заказа еды на самовывоз. REST API: `http://localhost:8080/api/v1`.
Поля запросов и ответов описаны в [OpenAPI](docs/openapi.yaml).

## Запуск

```bash
docker compose up --build --wait
curl -fsS http://localhost:8080/api/v1/products
```

Для локального запуска достаточно Docker Compose v2 с BuildKit. `.env` необязателен:
[.env.example](.env.example) перечисляет порт API и пароли локальных БД. Данные PostgreSQL
и Kafka сохраняются после `docker compose down`. Инициализация пользователей БД выполняется
при создании пустого тома.

## Как устроено оформление

- `catalog` отвечает за меню, цены и доступность. `ordering` — за заказы и их статусы.
  У сервисов отдельные БД и миграции Liquibase. Nginx направляет REST-запросы в нужный сервис.
- REST- и gRPC-обработчики используют `suspend`. Корутина ожидает ответ R2DBC или gRPC
  без блокировки потока. При создании заказа `ordering` одним gRPC-вызовом запрашивает
  все товары. Ответ каталога отделяет отсутствующие ID (`missing_product_ids`) от
  существующих, но недоступных товаров. Со старым каталогом `ordering` выводит
  отсутствующие ID из разницы между запросом и полученными товарами.
- Снимок цен и названий, заказ и запись в `order_outbox` сохраняются
  в одной транзакции после проверки каталога.
- Фоновая задача отправляет записи `order_outbox` в Kafka. Обработчик читает их в историю
  с дедупликацией по `eventId`. При недоступности Kafka записи ждут в БД; заказы продолжают
  оформляться. По умолчанию используется тема `order-history.v1`. Compose рассчитан на
  один экземпляр `ordering`.

## Вызовы API

```bash
BASE=http://localhost:8080/api/v1
curl -i -X POST "$BASE/orders" -H 'Content-Type: application/json' \
  -d '{"items":[{"productId":"20000000-0000-0000-0000-000000000001","quantity":2}]}'
```

Ответ `201 Created` содержит заказ и `Location: /api/v1/orders/{id}`. Клиент передаёт
до 100 разных товаров, по 1–99 единиц каждого. Суммы выражены целыми числами в копейках.

```bash
ORDER_ID='<id из ответа>'
curl -fsS "$BASE/orders/$ORDER_ID"
curl -fsS -X PATCH "$BASE/orders/$ORDER_ID/status" -H 'Content-Type: application/json' \
  -d '{"status":"PREPARING","expectedStatus":"CREATED"}'
curl -fsS "$BASE/orders/$ORDER_ID/history"
```

Статусы: `CREATED → PREPARING → READY → COMPLETED`. Отмена (`CANCELLED`) возможна из
`CREATED`. После `409 ORDER_STATUS_CONFLICT` следует перечитать заказ перед повторным действием.
История появляется асинхронно; актуальный статус всегда возвращает `GET /orders/{id}`.

Ошибки приложений возвращаются как JSON с `code`, `message` и `productIds`. Примеры:

| HTTP | `code` |
|---|---|
| `400` | `INVALID_REQUEST`, `INVALID_ORDER` |
| `404` | `ORDER_NOT_FOUND` |
| `409` | `ORDER_STATUS_CONFLICT`, `INVALID_ORDER_STATUS_TRANSITION` |
| `422` | `PRODUCTS_NOT_FOUND`, `PRODUCTS_UNAVAILABLE`, `ORDER_AMOUNT_TOO_LARGE` |
| `503` | `CATALOG_UNAVAILABLE` |
| `504` | `CATALOG_TIMEOUT` |

Новый заказ зависит от каталога; чтение сохранённого заказа — только от БД `ordering`.
Дедлайн gRPC — 500 мс на попытку, общий бюджет — 1,2 с. Только `UNAVAILABLE` допускает
один повтор чтения каталога. При `docker compose stop catalog` это можно проверить через REST.

## Проверки

```bash
./gradlew ktlintCheck test
```

Нужны JDK 21 и запущенный Docker. `:integration-tests:test` использует Testcontainers:
раздельные БД, реальный gRPC, Kafka, сбой и восстановление брокера, повторную доставку
и остановку приложения во время оформления. Для форматирования: `./gradlew ktlintFormat`.

## Перенос заказов из лабораторной №1

Compose создаёт новый том БД. Для разового переноса в пустую БД `ordering` после миграций
можно выгрузить таблицы из запущенного PostgreSQL лабораторной №1. История Kafka появится
только для событий, совершённых после переноса.

```bash
docker exec <контейнер_lab1_postgres> pg_dump -U <пользователь_lab1> -d <БД_lab1> \
  --data-only --table=public.orders --table=public.order_items |
  docker compose exec -T postgres psql -U ordering -d ordering -1 -v ON_ERROR_STOP=1
```
