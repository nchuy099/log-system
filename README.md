# Java Log Ingestion

## 1. Giới thiệu

Project gồm 2 thành phần:

- `log-ingest-service`: Spring Boot service nhận log JSON qua `POST /logs`, enqueue vào queue trong bộ nhớ, gom batch và ghi xuống PostgreSQL.
- `log-producer`: ứng dụng Java CLI sinh log ngẫu nhiên và bắn request vào ingest service để test tải.

Mô hình hiện tại:

```text
log-producer
  -> POST /logs
  -> log-ingest-service
  -> ArrayBlockingQueue
  -> 1 worker
  -> batch insert PostgreSQL
```

Hành vi chính:

- Request vào API chỉ enqueue rồi trả response, không chờ ghi DB xong mới trả.
- Queue còn chỗ thì trả `202 Accepted`.
- Queue đầy thì trả `429 Too Many Requests`.
- Worker gom batch theo `batch-size` hoặc `flush-interval-ms`.
- Nếu ghi DB lỗi thì retry theo số lần cấu hình; hết retry thì ghi vào dead-letter file.

## 2. Cài đặt

### Prerequisites

- Linux/macOS hoặc máy ảo có shell `bash`
- Java 21
- `javac` và `jar`
- Docker Engine + Docker Compose plugin nếu chạy bằng container
- PostgreSQL 16 nếu chạy local không qua Docker
- `psql` để tạo database/schema khi chạy local

### Cấu hình hiện tại

`log-ingest-service/src/main/resources/application.yml`

```yaml
server:
  port: 8080
  tomcat:
    threads:
      max: 300
      min-spare: 50
    accept-count: 1000
    max-connections: 10000

ingest:
  queue-capacity: 5000
  worker-count: 1
  batch-size: 1000
  flush-interval-ms: 1000
```

`log-producer/src/main/resources/application.yml`

```yaml
producer:
  target-url: http://localhost:8080/logs
  response-log-path: runtime/producer-response-log.ndjson
  tps: 1000
  ramp-up-seconds: 30
  duration-seconds: 300
```

### Chạy bằng Docker

Stack Docker hiện tại chỉ gồm:

- `postgres`
- `ingest`

Lệnh chạy:

```bash
DOCKER_BUILDKIT=1 docker compose up -d --build
```

Dừng stack:

```bash
docker compose down
```

Kiểm tra nhanh:

```bash
docker compose ps
curl http://localhost:8080/actuator/health
```

Lưu ý:

- PostgreSQL map ra host qua cổng `5433`
- Ingest service map ra host qua cổng `8080`

### Chạy local

Tạo database:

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

File phản hồi của producer được ghi tại:

```text
log-producer/runtime/producer-response-log.ndjson
```

## 3. Các kịch bản test

Mục này để sẵn form ghi kết quả từ `log-producer`. Khi chạy test, điền thêm số liệu thực tế vào từng kịch bản.

### Kịch bản 1: Baseline 100 TPS

Mục tiêu:

- Kiểm tra hệ thống ổn định ở tải thấp
- Xác nhận request thành công liên tục, queue không tăng đột biến

Cấu hình producer:

```yaml
producer:
  tps: 100
  ramp-up-seconds: 0
  duration-seconds: 300
```

Thống kê:

- averageLatency=...ms
- p50=...ms
- p95=...ms
- p99=...ms
- success=...
- failed=...
- statusCode 202=...
- statusCode 429=...

Ghi chú:

- ...

### Kịch bản 2: Mức tải trung bình 500 TPS

Mục tiêu:

- Kiểm tra khả năng batch insert trong điều kiện tải ổn định
- Theo dõi queue, retry và dead-letter nếu có

Cấu hình producer:

```yaml
producer:
  tps: 500
  ramp-up-seconds: 10
  duration-seconds: 300
```

Thống kê:

- averageLatency=...ms
- p50=...ms
- p95=...ms
- p99=...ms
- success=...
- failed=...
- statusCode 202=...
- statusCode 429=...

Ghi chú:

- ...

### Kịch bản 3: Mức tải cao 1000 TPS

Mục tiêu:

- Kiểm tra ngưỡng hiện tại của ingest service
- Xác định latency tăng do network, Tomcat, queue hay DB

Cấu hình producer:

```yaml
producer:
  tps: 1000
  ramp-up-seconds: 30
  duration-seconds: 300
```

Thống kê:

- averageLatency=...ms
- p50=...ms
- p95=...ms
- p99=...ms
- success=...
- failed=...
- statusCode 202=...
- statusCode 429=...

Ghi chú:

- ...

### Kịch bản 4: Overload / Stress

Mục tiêu:

- Chủ động đẩy hệ thống vào vùng quá tải
- Xem request fail theo dạng nào: timeout, client abort, 429, DB chậm

Cấu hình producer:

```yaml
producer:
  tps: ...
  ramp-up-seconds: ...
  duration-seconds: ...
```

Thống kê:

- averageLatency=...ms
- p50=...ms
- p95=...ms
- p99=...ms
- success=...
- failed=...
- statusCode 202=...
- statusCode 429=...

Ghi chú:

- ...

### Nguồn số liệu cần đối chiếu khi test

- Log producer trên stdout
- File `log-producer/runtime/producer-response-log.ndjson`
- Log của `log-ingest-service`
- `curl http://localhost:8080/actuator/health`
- Dead-letter file: `log-ingest-service/runtime/failed-logs.ndjson` hoặc volume `/app/runtime/failed-logs.ndjson` khi chạy Docker
