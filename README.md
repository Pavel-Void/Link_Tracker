# LinkTracker

[![CI](https://github.com/Pavel-Void/Link_Tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/Pavel-Void/Link_Tracker/actions/workflows/ci.yml)

LinkTracker — система из трёх сервисов:
- **bot** (порт `8080`) — Telegram-бот, принимает команды пользователя и показывает уведомления.
- **scrapper** (порт `8081`) — хранит подписки на ссылки, периодически проверяет обновления и отправляет их в Kafka.
- **ai-agent** (порт `8082`) — интеллектуальный посредник, который фильтрует, группирует и суммаризирует обновления перед отправкой в бот.

## Архитектура

- Пользователь общается с **bot** через Telegram.
- **bot** обращается к **scrapper** по HTTP (`APP_SCRAPPER_BASE_URL`).
- **scrapper** хранит данные в PostgreSQL и отправляет сырые события в Kafka (топик `link.raw-updates`).
- **ai-agent** считывает сырые обновления, обрабатывает их и отправляет результат в Kafka (топик `link.processed-updates`).
- **bot** считывает обработанные сообщения и отправляет уведомления пользователю:
  - по умолчанию через Kafka (`app.notifications.transport=kafka`);
  - опционально по HTTP (`app.notifications.transport=http`).

## Стек

- Java 25
- Spring Boot 4
- PostgreSQL 16
- Kafka (KRaft, 3 брокера)
- Valkey (Redis-compatible)
- Hugging Face API (для суммаризации)
- Liquibase
- Maven (минимум `3.9.12`)

## Требования

- JDK 25
- Maven 3.9.12+
- Docker + Docker Compose
- Доступ к Telegram API (при необходимости через VPN/прокси)
- Токен Hugging Face API (для работы суммаризации)

---

## Переменные окружения

### `bot`

Обязательные .env:

- `TELEGRAM_BOT_TOKEN` — токен Telegram-бота
- `APP_SCRAPPER_BASE_URL` — URL scrapper, например `http://localhost:8081`

Опциональные (с дефолтами из конфига):

- `APP_NOTIFICATIONS_TRANSPORT` (`kafka`/`http`, по умолчанию `kafka`)
- `APP_KAFKA_TOPIC` (по умолчанию `link.processed-updates`)
- `APP_KAFKA_DLQ_TOPIC` (по умолчанию `link-updates-dlq`)
- `APP_KAFKA_GROUP_ID` (по умолчанию `bot-notifications`)
- `APP_KAFKA_MAX_ATTEMPTS` (по умолчанию `3`)
- `APP_KAFKA_RETRY_BACKOFF_MS` (по умолчанию `1000`)
- `APP_KAFKA_SERIALIZATION_FORMAT` (`json`/`avro`, по умолчанию `json`)
- `APP_KAFKA_SCHEMA_REGISTRY_URL` (по умолчанию `http://localhost:8086`)
- `KAFKA_BOOTSTRAP_SERVERS` (по умолчанию `localhost:9094,localhost:9095,localhost:9096`)

### `scrapper`

Обязательные .env:

- `APP_BOT_BASE_URL` — URL bot, например `http://localhost:8080`
- `GITHUB_TOKEN`
- `STACKOVERFLOW_KEY`
- `STACKOVERFLOW_ACCESS_KEY`

Опциональные:

- `APP_NOTIFICATIONS_TRANSPORT` (`kafka`/`http`, по умолчанию `kafka`)
- `APP_KAFKA_TOPIC` (по умолчанию `link.raw-updates`)
- `APP_KAFKA_SERIALIZATION_FORMAT` (`json`/`avro`, по умолчанию `json`)
- `APP_KAFKA_SCHEMA_REGISTRY_URL` (по умолчанию `http://localhost:8086`)
- `KAFKA_BOOTSTRAP_SERVERS` (по умолчанию `localhost:9094,localhost:9095,localhost:9096`)
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`

### `ai-agent`

Обязательные .env:

- `HF_API_TOKEN` — токен Hugging Face API.

Опциональные:

- `APP_KAFKA_RAW_TOPIC` (по умолчанию `link.raw-updates`)
- `APP_KAFKA_PROCESSED_TOPIC` (по умолчанию `link.processed-updates`)
- `KAFKA_BOOTSTRAP_SERVERS` (по умолчанию `localhost:9094,localhost:9095,localhost:9096`)

---

## Быстрый запуск (локально)

### 1) Поднять инфраструктуру

```bash
docker compose up -d postgres kafka-1 kafka-2 kafka-3 kafka-init kafka-ui valkey-master
```

kafka-init создаёт топики idempotent-способом (--if-not-exists).

### 2) Прогнать миграции БД

```bash
docker compose --profile migrate up --abort-on-container-exit liquibase
```

### 3) Запустить сервисы через IDE или терминал

```bash
mvn -pl bot spring-boot:run
mvn -pl scrapper spring-boot:run
mvn -pl ai-agent spring-boot:run
```

## AI-Agent: Интеллектуальная обработка

Сервис `ai-agent` выступает промежуточным звеном в обработке уведомлений, обеспечивая:

1. **Фильтрация (Filtering)**:
   - Игнорирование коротких сообщений (менее 20 символов).
   - Удаление обновлений, содержащих стоп-слова (spam, ads, promo).
   - Исключение обновлений от системных аккаунтов.
2. **Суммаризация (Summarization)**:
   - Если текст обновления превышает 300 символов, используется модель `facebook/bart-large-cnn` для создания краткой выжимки через Hugging Face Inference API.
3. **Приоритизация (Prioritization)**:
   - Анализ текста на наличие критических ключевых слов (urgent, critical, security).
   - Назначение приоритета: `HIGH`, `MEDIUM` или `LOW`.
4. **Группировка (Grouping)**:
   - Буферизация обновлений в течение 30 секунд.
   - Объединение нескольких уведомлений для одного пользователя в одно компактное сообщение со списком изменений.

## Kafka и уведомления

### Топики

* `link.raw-updates` — сырые обновления из Scrapper в AI-Agent.

* `link.processed-updates` — обработанные обновления из AI-Agent в Bot.

* `link-updates-dlq` — сообщения, ушедшие в DLQ после ошибок.

### Форматы сообщений

* json (по умолчанию): совместим с HTTP DTO LinkUpdate

* avro: через Schema Registry, схема:

* scrapper/src/main/resources/avro/link-update.avsc

* bot/src/main/resources/avro/link-update.avsc

## Почему выбраны такие настройки Kafka

`partitions=6`
* Даёт параллелизм по обработке и запас по росту нагрузки.
* Для учебного/pet production-сценария 6 партиций — разумный баланс между пропускной способностью и операционной сложностью.

`replication-factor=3`
- Кластер состоит из 3 брокеров, и каждая партиция реплицируется на все 3.
- Это позволяет пережить потерю одного брокера без потери данных и без остановки обработки.

`acks=all (producer)`
- Продюсер считает запись успешной только после подтверждения от ISR.
- Это снижает риск “тихой” потери сообщения при сбоях.

`min.insync.replicas=2`
- Запись подтверждается, только если синхронны минимум 2 реплики.
- В паре с acks=all это защищает от подтверждения записи при потере кворума.

`Ключ сообщения = link id`
- События по одной и той же ссылке стабильно попадают в одну партицию.
- Внутри этой партиции сохраняется порядок событий — критично для корректной обработки обновлений одной ссылки.

`Retry + DLQ`
- Ошибки обработки в bot не теряются: сначала retry (max-attempts, retry-backoff-ms), затем сообщение уходит в DLQ.
- Это упрощает диагностику и повторный разбор проблемных сообщений.

`Outbox в scrapper`
- Отправка в Kafka идёт через notification_outbox: сначала запись в БД, затем relay-публикация.
- Такой подход уменьшает риск рассинхронизации “состояние в БД обновлено, а событие не отправлено”.

`Producer batching (batch-size, linger-ms)`
- batch-size=32768 и linger-ms=20 повышают эффективность отправки:
- меньше сетевых round-trip.
- выше throughput при burst-нагрузке.
- Цена: небольшая дополнительная задержка (до linger.ms) ради лучшей утилизации брокеров и сети.

## Бот умеет:

- Отслеживать изменения на веб-страницах через определённый промежуток времени.
- Уведомлять пользователя о найденных изменениях на отслеживаемых сайтах через API.
- Позволяет пользователю управлять своими отслеживаемыми ссылками.
- Предоставляет удобный интерфейс для взаимодействия с ботом(в виде списка команд).
- Показывает список команд при вводе команды /help.
- Показывает список отслеживаемых ссылок при вводе команды /list.
- Позволяет пользователю добавлять новые ссылки для отслеживания через команду /track.
- Позволяет пользователю удалять отслеживаемые ссылки через команду /untrack.

