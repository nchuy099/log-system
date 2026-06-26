# Config & Run

## 3. Cấu hình quan trọng

### 3.1 Ingest service

File: [application.yml](/home/nchuy099/log-ingestion/log-ingest-service/src/main/resources/application.yml)

```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/log_ingestion?reWriteBatchedInserts=true

ingest:
  dead-letter-path: runtime/failed-logs.ndjson
  # stats-csv-path: runtime/ingest-stats.csv
  queue-capacity: 5000
  worker-count: 1
  batch-size: 1000
  flush-interval-ms: 1000
  retry-max-retries: 3
  retry-base-delay-ms: 1000
```

Ý nghĩa:

- `queue-capacity`: số log tối đa nằm trong queue trước khi bắt đầu reject.
- `worker-count`: số worker đọc queue và ghi DB song song.
- `batch-size`: số bản ghi tối đa trong một lần insert.
- `flush-interval-ms`: thời gian chờ tối đa trước khi flush batch chưa đầy.
- `retry-max-retries`: số lần retry khi insert lỗi.
- `retry-base-delay-ms`: mốc backoff cơ sở.
- `stats-csv-path`: file CSV tùy chọn để ghi snapshot thống kê ingestion mỗi 5 giây.

### 3.2 Producer

File: [application.yml](/home/nchuy099/log-ingestion/log-producer/src/main/resources/application.yml)

```yaml
producer:
  target-url: http://localhost:8080/logs
  response-log-path: runtime/producer-response-log.ndjson
  # stats-csv-path: runtime/producer-stats.csv
  tps: 4000
  ramp-up-seconds: 30
  duration-seconds: 480
```

Để chạy đúng bài toán 1.000 log/s, đổi thành:

```yaml
producer:
  target-url: http://localhost:8080/logs
  response-log-path: runtime/producer-response-log.ndjson
  stats-csv-path: runtime/producer-stats.csv
  tps: 1000
  ramp-up-seconds: 10
  duration-seconds: 300
```

## 4. Chạy hệ thống

### 4.1 Prerequisites

- Java 21
- Docker Engine + Docker Compose plugin
- Hoặc PostgreSQL local nếu không chạy Docker

### 4.2 Chạy bằng Docker

File compose hiện có: [docker-compose.yml](/home/nchuy099/log-ingestion/docker-compose.yml)

Khởi động:

```bash
DOCKER_BUILDKIT=1 docker compose up -d --build
```

Kiểm tra:

```bash
docker compose ps
curl http://localhost:8080/actuator/health
curl http://localhost:8080/stats
```

Dừng:

```bash
docker compose down
```

### 4.3 Chạy ingest service local

```bash
cd log-ingest-service
./gradlew bootRun
```

### 4.4 Chạy producer local

```bash
cd log-producer
mkdir -p build/classes
javac --release 21 -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/. build/classes/
java -cp build/classes com.example.logproducer.Main
```
