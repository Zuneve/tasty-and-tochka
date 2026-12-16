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

## Клиент (лабораторная №4)

Кроссплатформенное приложение для Android и iOS на Kotlin Multiplatform и Compose Multiplatform в папке
[`client/`](client). Пользовательские сценарии: [USE_CASES.md](USE_CASES.md), скриншоты: [`screens/`](screens).
Тестовый аккаунт не нужен: в backend нет авторизации.

### Что нужно
JDK 21, Android Studio (SDK и эмулятор), Xcode с симулятором iOS, Docker. Первая сборка Kotlin/Native скачивает
компилятор с `download.jetbrains.com`, поэтому нужен доступ к этому хосту (под корпоративным прокси он может быть закрыт).

### 1. Запустить backend
```bash
docker compose up --build --wait
```
Клиент ходит на `http://localhost:8080/api/v1`.

### 2. Запустить на Android (эмулятор)
```bash
cd client
./gradlew :androidApp:assembleDebug
adb reverse tcp:8080 tcp:8080          # нужно после каждого запуска эмулятора
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb shell am start -n ru.gusev.tastyandtochka.client/ru.gusev.tastyandtochka.client.android.MainActivity
```
Или открыть папку `client` в Android Studio и запустить конфигурацию `androidApp`.
`adb reverse` пробрасывает `localhost:8080` эмулятора на Mac: прямой адрес `10.0.2.2` в некоторых сетях не работает.

### 3. Запустить на iOS (симулятор)
Открыть `client/iosApp/iosApp.xcodeproj` в Xcode, выбрать iPhone-симулятор и нажать Run. Первая сборка долгая:
Xcode запускает Gradle для общего кода. Из терминала:
```bash
cd client/iosApp
xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination "platform=iOS Simulator,name=iPhone 18 Pro" -derivedDataPath /tmp/ios-dd \
  CODE_SIGNING_ALLOWED=NO build
xcrun simctl install booted /tmp/ios-dd/Build/Products/Debug-iphonesimulator/iosApp.app
xcrun simctl launch booted ru.gusev.tastyandtochka.client.ios
```
Симулятор ходит на `localhost:8080` без дополнительных шагов.

### Реальное устройство (iPhone)
1. iPhone и компьютер в одной Wi-Fi сети (без изоляции клиентов).
2. Открыть backend для сети: в `.env` задать `APP_BIND=0.0.0.0`, затем `docker compose up -d --wait`.
3. Узнать IP компьютера: `ipconfig getifaddr en0`.
4. Xcode → target `iosApp` → Signing & Capabilities: выбрать Team (подойдёт личный Apple ID) и задать уникальный Bundle Identifier.
5. Build Settings → `BACKEND_BASE_URL` = `http://<IP компьютера>:8080/api/v1`.
6. На iPhone включить Developer Mode (Настройки → Конфиденциальность и безопасность), подключить кабелем, выбрать устройство и нажать Run.
7. При первом запуске доверять разработчику (Настройки → Основные → VPN и управление устройством) и разрешить доступ к локальной сети.

Android: `adb reverse tcp:8080 tcp:8080` работает и для телефона по USB; по Wi-Fi укажите IP в `BaseUrl.android.kt`.
Приложение разрешает обычный HTTP только для локальной разработки (Android `usesCleartextTraffic`, iOS `NSAllowsLocalNetworking`);
для удалённого сервера нужен HTTPS.

### Как показать ошибки
```bash
docker compose stop catalog      # меню и оформление: «Сервер временно недоступен», 503
docker compose pause ordering    # оформление зависает 15 с и заканчивается таймаутом
docker compose unpause ordering
docker compose exec -T postgres psql -U postgres -d catalog \
  -c "update products set available=false where name='Лимонад'"   # 422 для блюда уже в корзине
```

### Архитектура клиента
- `client/shared/commonMain` — вся логика и весь интерфейс: сетевой слой (Ktor), модели, корзина, хранилище номеров
  заказов, `ViewModel` и экраны Compose. Платформенный код только в `androidMain` и `iosMain`: адрес backend и
  HTTP-движок (OkHttp на Android, Darwin на iOS).
- `client/androidApp` и `client/iosApp` — тонкие оболочки, которые запускают общий `App()`.
- MVVM: экран подписывается на `StateFlow` с одним объектом состояния своей `ViewModel`; `ViewModel` переживает
  пересоздание `Activity` (поворот экрана), а корзина и номера заказов живут в `AppContainer`.
- Навигация: `navigation-compose` с типизированными маршрутами: меню → корзина → заказ, меню → заказы → заказ.
- Сеть: единый `TastyApi`; любой сбой превращается в типизированный `ApiException` (нет связи, таймаут, ошибка сервера,
  отказ), а тексты для пользователя собирает слой интерфейса. Запросы на изменение данных не повторяются автоматически.
