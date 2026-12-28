# LinkTracker

[![CI](https://github.com/Pavel-Void/Link_Tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/Pavel-Void/Link_Tracker/actions/workflows/ci.yml)

LinkTracker — Telegram-бот для отслеживания обновлений на GitHub и Stack Overflow. Пользователь добавляет ссылку, а бот присылает уведомление, когда появляются новые события.

- На GitHub отслеживаются новые issues и pull requests публичных репозиториев.
- На Stack Overflow отслеживаются новые ответы и комментарии к вопросу.
- Подписками можно управлять командами `/track`, `/untrack` и `/list`. Справка доступна по `/help`.
- Ссылки проверяются примерно раз в минуту. При ошибках проверки интервал повтора увеличивается.
- Приватные GitHub-репозитории не поддерживаются.

## Скриншоты

"Будут добавлены позже"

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

## Быстрый запуск

Для локального запуска понадобятся JDK 25, Docker с Docker Compose, IntelliJ IDEA с поддержкой Spring Boot и доступ к Telegram API. Maven Wrapper входит в репозиторий. Токен Hugging Face нужен только для включения внешней суммаризации.

### 1. Подготовить переменные окружения

Создай в корне проекта файл `.env` с паролем для локальной базы:

```dotenv
POSTGRES_PASSWORD=замени_на_свой_пароль
```

Создай `scrapper/.env`. Значение `DB_PASSWORD` должно совпадать с `POSTGRES_PASSWORD`:

```dotenv
DB_PASSWORD=замени_на_свой_пароль
APP_SERVICE_TOKEN=замени_на_общий_секрет
APP_BOT_BASE_URL=http://localhost:8080
```

Создай `bot/.env`. Укажи тот же `APP_SERVICE_TOKEN` и токен бота, полученный у [BotFather](https://t.me/BotFather):

```dotenv
TELEGRAM_BOT_TOKEN=токен_telegram_бота
APP_SERVICE_TOKEN=замени_на_общий_секрет
APP_SCRAPPER_BASE_URL=http://localhost:8081
```

Используй собственные случайные значения для пароля базы и общего секрета. Файлы `.env` содержат секреты и не должны попадать в репозиторий.

### 2. Запустить инфраструктуру

Из корня проекта выполни:

```bash
docker compose up -d postgres kafka-1 kafka-2 kafka-3 kafka-init kafka-ui valkey-master
```

Compose запускает PostgreSQL, Kafka и Valkey локально. `kafka-init` создаёт необходимые топики. Опубликованные порты привязаны к `127.0.0.1`.

### 3. Запустить приложения

Открой корневой Maven-проект в IntelliJ IDEA, выбери JDK 25 и дождись импорта. Выбери конфигурацию **Link Tracker All** и нажми **Run**. Она запускает Scrapper, AI-Agent и Bot. При старте Scrapper применяет миграции Liquibase.

Проверь состояние сервисов по адресам:

- Scrapper — `http://localhost:8081/health`
- AI-Agent — `http://localhost:8082/actuator/health`
- Bot — `http://localhost:8011/health`

Открой своего бота в Telegram, отправь `/start`, затем добавь ссылку командой `/track`. После добавления создай issue или pull request в публичном репозитории и дождись уведомления. Команда `/list` показывает подписки.

### Дополнительные настройки

- `GITHUB_PUBLIC_TOKEN` в `scrapper/.env` повышает квоту GitHub API. При использовании токена Scrapper проверяет публичность репозитория перед загрузкой содержимого.
- `STACKOVERFLOW_KEY` или `APP_STACKOVERFLOW_KEY` в `scrapper/.env` повышает квоту Stack Exchange API.
- AI-Agent по умолчанию использует `stub` и передаёт исходный текст. Для внешней суммаризации укажи переменные окружения `AI_SUMMARIZATION_PROVIDER=huggingface`, `HF_API_TOKEN` и `AI_SUMMARIZATION_ALLOWED_URLS` в конфигурации запуска AI-Agent. Последняя переменная содержит разрешённые публичные URL через запятую.
- Инфраструктурная конфигурация Compose предназначена для локальной разработки. При развёртывании на сервере настрой секреты, аутентификацию и шифрование Kafka и Valkey.

## Проверка проекта

Для запуска сборки и тестов с Testcontainers потребуется работающий Docker:

```bash
./mvnw -s .mvn/settings.xml -P ci verify
```

В Windows вместо `./mvnw` используй `mvnw.cmd`. GitHub Actions также запускает сборку, проверки качества и тесты.

## AI-Agent: Интеллектуальная обработка

Сервис `ai-agent` выступает промежуточным звеном в обработке уведомлений, обеспечивая:

1. **Фильтрация (Filtering)**:
   - Игнорирование коротких сообщений (менее 5 символов по умолчанию).
   - Удаление обновлений, содержащих стоп-слова (spam, ads, promo).
   - Исключение обновлений от системных аккаунтов.
2. **Суммаризация (Summarization)**:
   - По умолчанию сервис передаёт исходный текст. При выборе Hugging Face внешняя модель получает только обновления длиннее 300 символов для явно разрешённых ссылок.
3. **Приоритизация (Prioritization)**:
   - Анализ текста на наличие критических ключевых слов (urgent, critical, security).
   - Назначение приоритета: `HIGH`, `MEDIUM` или `LOW`.
4. **Публикация**:
   - Каждое обновление публикуется отдельно. Запись во входном топике подтверждается после подтверждения публикации в выходном топике.

## Kafka и уведомления

### Топики

* `link.raw-updates` — сырые обновления из Scrapper в AI-Agent.

* `link.processed-updates` — обработанные обновления из AI-Agent в Bot.

* `link-updates-dlq` — сообщения, ушедшие в DLQ после ошибок.

### Форматы сообщений

* json (по умолчанию): совместим с HTTP DTO LinkUpdate

* avro: binary Avro goes directly from scrapper to Kafka (bypassing ai-agent); Schema Registry is required. Schemas:

* scrapper/src/main/resources/avro/link-update.avsc

* bot/src/main/resources/avro/link-update.avsc

Scrapper использует один Valkey cache для ответов списка подписок (`APP_CACHE_ENABLED`, `APP_CACHE_TTL_MS`); локально Compose поднимает один Valkey master.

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
