# Java Log Ingestion

Hệ thống gồm 2 ứng dụng trong cùng repo:

- `log-ingest-service`: Spring Boot service nhận log JSON, đẩy vào bounded queue, gom batch và ghi PostgreSQL.
- `log-producer`: Java CLI app sinh log ngẫu nhiên và bắn `POST /logs` theo TPS cấu hình.

## Kiến trúc

```text
Producer
  -> POST /logs
  -> log-ingest-service
  -> ArrayBlockingQueue
  -> batch workers
  -> PostgreSQL
```

Luồng chính:

1. Request đi vào `POST /logs`.
2. Service validate request, map sang `LogEvent`, rồi `offer` vào queue.
3. Queue còn chỗ thì trả `202`; đầy thì trả `429`.
4. Worker poll queue, gom batch theo `batch-size` hoặc `flush-interval-ms`.
5. Repository ghi DB bằng `JdbcTemplate.batchUpdate`.
6. Nếu DB lỗi thì retry tối đa 3 lần với backoff `1s`, `2s`, `4s`.
7. Hết retry thì ghi batch sang file dead-letter cấu hình trong `ingest.dead-letter-path`.

## API

### `POST /logs`

Request:

```json
{
  "timestamp": "2026-06-23T10:15:30",
  "ip": "192.168.1.10",
  "method": "GET",
  "path": "/api/products",
  "status": 200
}
```

Response:

- `202 Accepted`: enqueue thành công
- `400 Bad Request`: validation fail
- `429 Too Many Requests`: queue đầy

### `GET /stats`

Ví dụ response:

```json
{
  "bucketTime": "2026-06-24T10:00:00",
  "totalLogs": 99500,
  "count2xx": 91000,
  "count3xx": 500,
  "count4xx": 6500,
  "count5xx": 1500
}
```

## Cấu hình ingest service

`log-ingest-service/src/main/resources/application.yml`

```yaml
ingest:
  dead-letter-path: runtime/failed-logs.ndjson
  queue-capacity: 100000
  worker-count: 4
  batch-size: 1000
  flush-interval-ms: 1000
  retry-max-retries: 3
  retry-base-delay-ms: 1000
  shutdown-drain-timeout-seconds: 30
  stats-aggregation-enabled: true
  stats-aggregation-fixed-delay-ms: 300000
  stats-aggregation-bucket-minutes: 5
```

## Cấu hình producer

Producer đọc cấu hình từ `log-producer/src/main/resources/application.yml`:

```yaml
producer:
  target-url: http://localhost:8080/logs
  tps: 1000
  duration-seconds: 300
  threads: 4
```

## Chạy local

Yêu cầu:

- PostgreSQL đang chạy trên `localhost:5432`
- Java 21
- `psql` để nạp schema

Tạo database và user local:

```bash
psql -h localhost -U postgres -c "CREATE USER log_ingestion WITH PASSWORD 'log_ingestion';"
psql -h localhost -U postgres -c "CREATE DATABASE log_ingestion OWNER log_ingestion;"
psql "postgresql://log_ingestion:log_ingestion@localhost:5432/log_ingestion" -f db/postgres/init/01-init.sql
```

Chạy ingest service:

```bash
cd log-ingest-service
./gradlew bootRun
```

Chạy producer:

```bash
cd log-producer
mkdir -p build/classes
javac --release 21 -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/. build/classes/
java -cp build/classes com.example.logproducer.Main
```

Hoặc chạy artifact đã build:

```bash
cd log-ingest-service && ./gradlew build
cd ../log-producer
mkdir -p build/classes build/libs
javac --release 21 -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/. build/classes/
jar --create --file build/libs/log-producer.jar --main-class com.example.logproducer.Main -C build/classes .
java -jar ../log-ingest-service/build/libs/log-ingest-service-0.1.0.jar
java -jar build/libs/log-producer.jar
```

Kiểm tra health:

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/stats
```

Theo dõi stats:

```bash
watch -n 2 curl http://localhost:8080/stats
```

## Scale ngang local

Chạy 3 instance `log-ingest-service` sau Nginx load balancer:

```bash
./scripts/run-ingest-cluster.sh
```

Load balancer nhận traffic tại:

```bash
curl http://localhost:8080/lb-healthz
```

Producer tiếp tục bắn vào:

```bash
http://localhost:8080/logs
```

Stats vẫn theo từng instance:

```bash
./scripts/stats-ingest-cluster.sh
curl http://localhost:8081/stats
curl http://localhost:8082/stats
curl http://localhost:8083/stats
```

Dừng cluster:

```bash
./scripts/stop-ingest-cluster.sh
```

## Docker monitoring stack

Stack Docker gồm:

- `postgres`
- `ingest1`, `ingest2`, `ingest3`
- `nginx`
- `cadvisor`
- `prometheus`
- `grafana`

Chạy stack:

```bash
docker compose up --build -d
```

Dừng stack:

```bash
docker compose down
```

Các endpoint chính:

```text
http://localhost:8080/logs
http://localhost:8080/lb-healthz
http://localhost:9090
http://localhost:3000
```

Grafana mặc định:

```text
user: admin
pass: admin
```

Grafana sẽ tự có:

- datasource `Prometheus`
- dashboard `Log Ingestion Containers`

Dashboard mặc định theo dõi:

- CPU usage per container
- RAM working set per container

Producer có thể tiếp tục bắn vào:

```text
http://localhost:8080/logs
```

## Kiểm thử overload

Các mức khuyến nghị:

- `100 log/s`
- `500 log/s`
- `1000 log/s`
- `2000 log/s`

Khi overload:

- `rejectedTotal` tăng do queue đầy
- `queueSize` có thể tăng mạnh trong lúc chạy
- `droppedTotal` chỉ tăng khi DB lỗi kéo dài và retry fail

## Monitoring demo

- `curl http://localhost:8080/stats`
- `top` hoặc `htop`
- file `runtime/failed-logs.ndjson` nếu cần kiểm tra dead-letter

## Hướng mở rộng

- Scale ngang nhiều ingest instance sau load balancer
- Thay internal queue bằng Kafka hoặc RabbitMQ
- Tách persistence worker thành service riêng
- Partition bảng log theo ngày
- Dùng Prometheus/Grafana cho metrics production
