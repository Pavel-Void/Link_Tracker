# Наблюдаемость (Observability)

В проекте LinkTracker реализован полноценный мониторинг состояния сервисов с использованием Prometheus и Grafana.

## Инструментарий мониторинга

Для обеспечения работы мониторинга используются следующие компоненты:

1. **Prometheus** (порт `9090`): Сбор и хранение метрик.
2. **Grafana** (порт `3000`): Визуализация метрик на дашбордах.
3. **Micrometer**: Библиотека внутри Spring Boot приложений для экспорта метрик в формате Prometheus.
4. **Kafka UI** (порт `8085`): Мониторинг очередей Kafka.

### Инструкция по запуску

Для запуска всего инструментария мониторинга выполните следующую команду в корне проекта:

```bash
docker compose up -d prometheus grafana kafka-ui
```

После запуска:
- **Prometheus** доступен по адресу: [http://localhost:9090](http://localhost:9090)
- **Grafana** доступна по адресу: [http://localhost:3000](http://localhost:3000) (логин/пароль по умолчанию: `admin`/`admin`)
- **Kafka UI** доступен по адресу: [http://localhost:8085](http://localhost:8085)

## Метрики приложений

Все сервисы экспортируют метрики через endpoint `/metrics` (для `bot` порт управления `8011`, для `scrapper` — `8081`).

### Основные метрики Bot

- `command_requests_total`: Количество обработанных команд Telegram-бота.
  - Теги: `command` (название команды).
- `command_duration_ms_seconds`: Время обработки команд.
- `sent_notification_total`: Общее количество отправленных уведомлений пользователям.
- `api_requests_total`: Запросы к внешним API (например, Scrapper).
  - Теги: `status`, `path`.

### Основные метрики Scrapper

- `api_requests_total`: Количество входящих HTTP-запросов.
  - Теги: `status`, `path`.
- `request_duration_ms_seconds`: Длительность обработки HTTP-запросов.
- `links_on_track_total`: Текущее количество отслеживаемых ссылок в системе.

## PromQL запросы для визуализации

Ниже приведены основные запросы, которые можно использовать в Grafana для создания дашбордов.

### 1. Интенсивность команд в Bot (RPS по командам)

**Описание**: Показывает, сколько раз в секунду вызывается каждая команда бота.

```promql
sum by (command) (rate(command_requests_total[1m]))
```

### 2. Время ответа команд (95-й перцентиль)

**Описание**: Позволяет отслеживать задержки при выполнении команд.

```promql
histogram_quantile(0.95, sum by (le, command) (rate(command_duration_ms_seconds_bucket[5m])))
```

### 3. Количество отслеживаемых ссылок

**Описание**: Мониторинг общей нагрузки на систему отслеживания.

```promql
links_on_track_total
```

### 4. Ошибки HTTP запросов (4xx и 5xx)

**Описание**: Отслеживание процента неудачных запросов к Scrapper API.

```promql
sum(rate(api_requests_total{status=~"4..|5.."}[5m])) / sum(rate(api_requests_total[5m]))
```

### 5. Потребление памяти JVM сервисами

**Описание**: Мониторинг использования кучи (Heap Memory) для предотвращения OOM.

```promql
jvm_memory_used_bytes{area="heap"}
```

### 6. Загрузка CPU сервисами

**Описание**: Процент использования процессорного времени.

```promql
process_cpu_usage * 100
```

## Настройка Grafana

1. Зайди в Grafana ([http://localhost:3000](http://localhost:3000)).
2. Перейди в **Connections -> Data Sources**.
3. Нажми **Add data source** и выберите **Prometheus**.
4. В поле URL введи `http://prometheus:9090`.
5. Нажми **Save & Test**.
6. Теперь можно создавать дашборды, используя PromQL запросы, приведенные выше.

## Графики метрик

