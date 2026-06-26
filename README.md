# Java Log Ingestion

Mỗi ngày hệ thống có thể phát sinh hàng chục triệu log, vì vậy bài toán ở repo này là xây dựng một service Java có khả năng nhận log liên tục, xử lý concurrent, gom batch và ghi xuống database hiệu quả.

Format log nghiệp vụ:

```text
<timestamp> <ip> <method> <path> <status>
```

Payload thực tế đang gửi vào service là JSON tương ứng:

```json
{
  "timestamp": "2026-06-26T09:15:00Z",
  "ip": "10.10.1.24",
  "method": "GET",
  "path": "/api/orders",
  "status": 200
}
```

## 1. Yêu cầu

- Có producer Java sinh log liên tục, cấu hình được TPS, mục tiêu demo `1.000 log/s`.
- Log phải đi qua internal queue trước khi xử lý.
- Hệ thống phải gom batch trước khi insert database.
- Nếu insert DB lỗi, retry tối đa `3` lần với exponential backoff.
- Có thống kê rõ ràng cho ingest và producer.
- Có cơ chế chống quá tải.
- Thiết kế phải có khả năng mở rộng.

## 2. Thiết kế hiện tại

Luồng xử lý:

```text
                    +----------------------+
                    |     log-producer     |
                    +----------------------+
                               |
                               v
                    +----------------------+
                    |      POST /logs      |
                    +----------------------+
                               |
                               v
                    +----------------------+
                    |    internal queue    |
                    +----------------------+
                               |
                               v
                    +----------------------+
                    |   BatchLogWorker(s)  |
                    +----------------------+
                               |
                               v
                    +----------------------+
                    |      PostgreSQL      |
                    +----------------------+
```

Các thành phần chính:

- `log-producer`: sinh log và bắn request liên tục vào `POST /logs`.
- `LogController`: nhận request và enqueue.
- `LogQueue`: hàng đợi nội bộ để tách tốc độ nhận request và tốc độ ghi DB.
- `BatchLogWorker`: đọc queue, gom batch, retry khi lỗi và ghi dead-letter nếu cần.
- `LogRepository`: thực hiện batch insert PostgreSQL.
- `LogMetrics`: giữ các số liệu received, inserted, rejected, dropped, TPS và average batch size.

### 2.1 Luồng xử lý

- `log-producer` gửi request liên tục vào `POST /logs`.
- `LogController` chỉ validate và enqueue, không ghi DB trực tiếp.
- `LogQueue` hấp thụ chênh lệch tốc độ giữa lúc nhận request và lúc ghi DB.
- `BatchLogWorker` đọc queue, gom batch theo `batch-size` hoặc `flush-interval-ms`.
- `LogRepository` batch insert xuống PostgreSQL.
- Nếu batch insert lỗi, worker retry tối đa `3` lần với backoff `1s -> 2s -> 4s`.
- Nếu vẫn lỗi sau retry, batch được ghi sang dead-letter file.

### 2.2 Hành vi nhận và ghi log

- Request được accept ngay sau khi enqueue thành công, không chờ DB insert xong.
- Queue còn chỗ: trả `202 Accepted`.
- Queue đầy: trả `429 Too Many Requests`.
- Batch flush khi đủ `batch-size` hoặc quá `flush-interval-ms`.

### 2.3 Thống kê

Service ingest hiện có các nguồn thống kê sau:

- `GET /stats`: trả về `received`, `inserted`, `rejected`, `dropped`, `queueSize`, `receiveTps`, `insertTps`, `avgBatchSize`.
- `LogMetrics`: tính TPS nhận và TPS insert theo cửa sổ 5 giây.
- CSV ingest: có thể bật file snapshot để lưu số liệu định kỳ phục vụ benchmark.

Producer hiện có các nguồn thống kê sau:

- stdout: in `sentTotal`, `sentSuccess`, `sentFailed`, `currentTps`, `averageLatency`, `p50`, `p95`, `p99`.
- CSV producer: có thể ghi thống kê định kỳ ra file để đối chiếu sau khi chạy.
- response log file: lưu kết quả từng request để soi lỗi hoặc mã trạng thái.

### 2.4 Chống quá tải

- Queue dùng dung lượng giới hạn để tránh ăn hết bộ nhớ khi tốc độ vào cao hơn tốc độ ghi DB.
- Khi queue đầy, service reject ngay bằng `429 Too Many Requests` thay vì tiếp tục nhận và làm hệ thống nghẽn dây chuyền.
- Controller chỉ enqueue nên thời gian giữ request ngắn, giảm nguy cơ block thread HTTP.
- Batch insert giúp giảm số round-trip tới DB, nhờ đó hạn chế quá tải ở tầng database.
- Retry có giới hạn `3` lần; nếu lỗi kéo dài thì batch bị đẩy sang dead-letter thay vì retry vô hạn.

### 2.5 Khả năng mở rộng

- Tăng `worker-count` để tăng số luồng batch insert chạy song song.
- Tăng `queue-capacity` để hấp thụ burst lớn hơn.
- Tăng `batch-size` để tối ưu throughput ghi DB nếu database còn chịu được.
- Điều chỉnh `flush-interval-ms` để cân bằng giữa latency và hiệu quả batch.
- Điều chỉnh Hikari pool size để phù hợp với số worker và sức chứa của PostgreSQL.
- Khi cần scale lớn hơn một instance, có thể thay internal queue bằng Kafka hoặc RabbitMQ để có durable queue và scale ngang nhiều consumer.

## 3. Cấu hình và cách chạy

Phần cấu hình chi tiết và lệnh chạy đã được tách sang [Config&Run.md](/home/nchuy099/log-ingestion/Config&Run.md).

## 4. Kịch bản demo đề bài

### 4.1 Kịch bản chuẩn 1.000 TPS

Điều kiện test:

- Container `ingest`: `0.5 CPU`, `512 MB RAM`.
- Container `postgres`: `0.5 CPU`, `512 MB RAM`.
- Chạy qua Docker Compose theo cấu hình hiện có trong [docker-compose.yml](/home/nchuy099/log-ingestion/docker-compose.yml).

Producer:

```yaml
producer:
  tps: 1000
  ramp-up-seconds: 10
  duration-seconds: 300
```

Ingest:

```yaml
ingest:
  queue-capacity: 5000
  worker-count: 1
  batch-size: 1000
  flush-interval-ms: 1000
  retry-max-retries: 3
  retry-base-delay-ms: 1000
```

Mục tiêu quan sát:

- `receiveTps` gần `1000`
- `insertTps` bám sát `receiveTps`
- `rejected` thấp hoặc bằng `0`
- `avgBatchSize` đủ lớn để chứng minh batch insert có hiệu quả

### 4.2 Thống kê thực tế từ lần chạy 1.000 TPS

Repo đã có sẵn 2 file CSV để đối chiếu:

- Ingest service: [1000tps/ingest-stats.csv](/home/nchuy099/log-ingestion/1000tps/ingest-stats.csv)
- Producer: [1000tps/producer-stats.csv](/home/nchuy099/log-ingestion/1000tps/producer-stats.csv)

Trích một phần thống kê ingest:

| timestamp | received | inserted | rejected | dropped | queueSize | receiveTps | insertTps | avgBatchSize |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 2026-06-26T09:38:41.135656623Z | 23261 | 22899 | 0 | 0 | 1 | 986 | 982 | 602.605 |
| 2026-06-26T09:38:46.136309617Z | 28262 | 27899 | 0 | 0 | 1 | 1000 | 1000 | 648.814 |
| 2026-06-26T09:38:51.136934966Z | 33263 | 32899 | 0 | 0 | 1 | 1000 | 1000 | 685.396 |
| 2026-06-26T09:38:56.137475253Z | 38263 | 37899 | 0 | 0 | 1 | 1000 | 1000 | 715.075 |
| 2026-06-26T09:39:01.138008616Z | 43264 | 42899 | 0 | 0 | 1 | 1000 | 1000 | 739.638 |

Nhận xét nhanh:

- Sau giai đoạn warm-up, `receiveTps` và `insertTps` giữ ổn định quanh mức `1000`.
- `rejected=0`, `dropped=0` trong đoạn mẫu.
- `queueSize` gần như bằng `1`, cho thấy worker theo kịp tốc độ nạp log.
- `avgBatchSize` tăng dần từ `602.605` lên `739.638`, tức là batch insert hoạt động ổn định hơn theo thời gian.
- Ở cuối file CSV, `received` và `inserted` đã bằng nhau, nên độ lệch trong các dòng giữa phiên là do log còn nằm trong queue hoặc đang chờ flush batch.

Đối chiếu dòng cuối của producer:

| timestamp | sentTotal | sentSuccess | sentFailed | currentTps | averageLatencyMs | p50LatencyMs | p95LatencyMs | p99LatencyMs |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 2026-06-26T09:43:07.518143108Z | 284999 | 284999 | 0 | 0 | 1.653 | 0.336 | 4.087 | 45.111 |

Nhận xét nhanh:

- Dòng cuối cho thấy `sentTotal=sentSuccess=284999`, `sentFailed=0`.
- Tại thời điểm kết thúc, `currentTps=0` là đúng vì producer đã dừng gửi log.
- Độ trễ tổng kết cuối phiên khá thấp: `averageLatencyMs=1.653`, `p50=0.336 ms`, `p95=4.087 ms`, `p99=45.111 ms`.

### 4.3 CPU và RAM ở lần chạy 1.000 TPS

Ảnh chụp tham chiếu:

Local machine:

Trước khi chạy:

![before-run-local-machine](1000tps/before-run-local-machine.png)

Trong khi chạy:

![during-run-local-machine](1000tps/during-run-local-machine.png)

Sau khi chạy:

![after-run-local-machine](1000tps/after-run-local-machine.png)

Docker stats:

Trước khi chạy:

![before-run-docker-stats](1000tps/before-run-docker-stats.png)

Trong khi chạy:

![during-run-docker-stats](1000tps/during-run-docker-stats.png)

Sau khi chạy:

![after-run-docker-stats](1000tps/after-run-docker-stats.png)

Tóm tắt local machine:

| Thời điểm | CPU quan sát | RAM sử dụng |
| --- | --- | --- |
| Trước khi chạy | mỗi core khoảng `2%` đến `7%` | `9.9 GB / 16.5 GB` (`60.0%`) |
| Trong khi chạy | mỗi core khoảng `23.9%` đến `39.6%` | `10.7 GB / 16.5 GB` (`64.7%`) |
| Sau khi chạy | mỗi core khoảng `1%` đến `8%` | `10.3 GB / 16.5 GB` (`62.3%`) |

Tóm tắt Docker containers:

| Thời điểm | postgres | ingest |
| --- | --- | --- |
| Trước khi chạy | CPU `0.02%`, RAM `20.31 MiB / 512 MiB` (`3.97%`) | CPU `0.60%`, RAM `155.3 MiB / 512 MiB` (`30.33%`) |
| Trong khi chạy | CPU `0.64%`, RAM `40.51 MiB / 512 MiB` (`7.91%`) | CPU `25.36%`, RAM `296.1 MiB / 512 MiB` (`57.84%`) |
| Sau khi chạy | CPU `0.09%`, RAM `67.32 MiB / 512 MiB` (`13.15%`) | CPU `0.14%`, RAM `195.3 MiB / 512 MiB` (`38.14%`) |

Nhận xét nhanh:

- Tải `1000 TPS` chủ yếu tiêu tốn CPU và RAM ở container `ingest`, không phải `postgres`.
- Trên máy local, RAM tăng từ `9.9 GB` lên `10.7 GB` trong lúc chạy rồi giảm còn `10.3 GB` sau khi kết thúc.
- Ở mức container, `ingest` tăng từ `155.3 MiB` lên `296.1 MiB` khi chạy tải, sau đó hạ còn `195.3 MiB`.
- `postgres` giữ mức tài nguyên thấp trong suốt bài test, nên áp lực chính nằm ở tầng nhận log, queue và batch worker.

## 5. Kịch bản kiểm tra

### 5.1 Kịch bản `1000tps`

Điều kiện test:

- Container `ingest`: `0.5 CPU`, `512 MB RAM`.
- Container `postgres`: `0.5 CPU`, `512 MB RAM`.
- `worker-count: 1`.
- `producer.tps: 1000`.

Nguồn số liệu:

- [1000tps/ingest-stats.csv](/home/nchuy099/log-ingestion/1000tps/ingest-stats.csv)
- [1000tps/producer-stats.csv](/home/nchuy099/log-ingestion/1000tps/producer-stats.csv)
- [1000tps](/home/nchuy099/log-ingestion/1000tps)

### 5.2 Kịch bản `4000tps`

Điều kiện test:

- Container `ingest`: `0.5 CPU`, `512 MB RAM`.
- Container `postgres`: `0.5 CPU`, `512 MB RAM`.
- `worker-count: 1`.
- `producer.tps: 4000`.

Nguồn số liệu:

- [4000tps/ingest-stats.csv](/home/nchuy099/log-ingestion/4000tps/ingest-stats.csv)
- [4000tps/producer-stats.csv](/home/nchuy099/log-ingestion/4000tps/producer-stats.csv)
- [4000tps](/home/nchuy099/log-ingestion/4000tps)

### 5.3 Kịch bản `4000tps-1cpu-2workers`

Điều kiện test:

- Container `ingest`: `1 CPU`, `512 MB RAM`.
- Container `postgres`: `0.5 CPU`, `512 MB RAM`.
- `worker-count: 2`.
- `producer.tps: 4000`.

Nguồn số liệu:

- [4000tps-1cpu-2workers/ingest-stats.csv](/home/nchuy099/log-ingestion/4000tps-1cpu-2workers/ingest-stats.csv)
- [4000tps-1cpu-2workers/producer-stats.csv](/home/nchuy099/log-ingestion/4000tps-1cpu-2workers/producer-stats.csv)
- [4000tps-1cpu-2workers](/home/nchuy099/log-ingestion/4000tps-1cpu-2workers)

### 5.4 Bảng so sánh kết quả

So sánh dưới đây lấy latency theo dòng cuối của file producer CSV. Hai cột `Avg receiveTps` và `Avg insertTps` được tính từ `ingest-stats.csv`, bỏ qua các dòng có giá trị `0`.

| Kịch bản | Tài nguyên ingest | Worker | Duration | Avg latency | P95 | P99 | Avg receiveTps | Avg insertTps |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `1000tps` | `0.5 CPU`, `512 MB` | 1 | `300s` | `0.984 ms` | `3.439 ms` | `7.223 ms` | `1007.611` | `1023.770` |
| `4000tps` | `0.5 CPU`, `512 MB` | 1 | `500s` | `22.997 ms` | `81.101 ms` | `128.605 ms` | `2179.858` | `2191.632` |
| `4000tps-1cpu-2workers` | `1 CPU`, `512 MB` | 2 | `500s` | `0.405 ms` | `0.317 ms` | `2.510 ms` | `3711.419` | `3783.476` |

Nhận xét nhanh:

- Hai kịch bản `4000 TPS` đều không có request fail ở dòng tổng kết cuối.
- `4000tps-1cpu-2workers` cho latency thấp hơn rất mạnh so với `4000tps` chạy `0.5 CPU`, `1 worker`.
- `avg receiveTps` và `avg insertTps` gần như bằng nhau ở cả 3 kịch bản, cho thấy ingest theo kịp tốc độ nhận trong toàn phiên đo.

## 6. Kết luận

Hệ thống hiện tại đã đáp ứng đúng bài toán ingest log: nhận log liên tục, đưa qua internal queue, gom batch để ghi PostgreSQL, retry tối đa `3` lần với exponential backoff, đồng thời có thống kê rõ ràng cho cả ingest và producer.

Kết quả benchmark cho thấy cấu hình tài nguyên ảnh hưởng trực tiếp đến throughput và latency. Với `4000tps`, khi `ingest` chỉ có `0.5 CPU` và `1 worker`, độ trễ tăng rõ rệt. Khi nâng lên `1 CPU` và `2 worker`, hệ thống giữ được `Avg receiveTps` và `Avg insertTps` cao hơn đáng kể, trong khi `P95` và `P99` giảm mạnh.

Điểm quan trọng là cả 3 kịch bản đều không ghi nhận `rejected` hay `dropped` ở kết quả tổng kết cuối, cho thấy cơ chế queue, batch insert và worker hiện tại vận hành ổn định trong các bài test đã đo. Nếu cần mở rộng thêm, hướng ưu tiên là tăng tài nguyên cho `ingest` và tăng `worker-count` trước khi chuyển sang kiến trúc queue ngoài như Kafka hoặc RabbitMQ.
