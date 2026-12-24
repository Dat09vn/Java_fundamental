# Kafka Microservices

Ví dụ event-driven gồm một `order-service` phát event `OrderCreatedEvent` lên Kafka và hai service độc lập cùng nhận event đó:

- `inventory-service`: xử lý thông tin sản phẩm và số lượng.
- `notification-service`: nhận thông tin đơn hàng để gửi thông báo.
- `payment-service`: xử lý thanh toán và lưu payment; sử dụng processed-event inbox để bỏ qua event trùng.

Hai consumer dùng **consumer group khác nhau**, vì vậy mỗi service đều nhận được mọi event. Kafka message được key bằng `orderId`.

## Yêu cầu

- Java 17+
- Maven 3.6+
- Docker Compose

## Chạy thử

Từ thư mục `kafka_microservices`:

1. Khởi động Kafka:

   ```bash
   docker compose up -d
   ```

2. Cài parent POM và module dùng chung `event-contract` vào Maven local repository (chỉ cần làm một lần, hoặc khi các POM/module này thay đổi):

   ```bash
   mvn -N install
   mvn -pl event-contract install -DskipTests
   ```

3. Mở ba terminal và chạy service bằng Spring Boot Maven Plugin. Order service cần Oracle XE đang chạy; xem [phần chạy order service với Oracle DB](#chạy-order-service-với-oracle-db) bên dưới:

   ```bash
   mvn -f inventory-service/pom.xml spring-boot:run
   ```

   ```bash
   mvn -f notification-service/pom.xml spring-boot:run
   ```

   ```bash
   ORACLE_PASSWORD=Oracle123 \
     mvn -f order-service/pom.xml spring-boot:run
   ```

Lệnh `spring-boot:run` biên dịch và chạy trực tiếp, không đóng gói executable JAR cho các service. Maven vẫn tạo các file trung gian trong `target/`; những file này được Git bỏ qua.

4. Tạo đơn hàng:

   ```bash
   curl -X POST http://localhost:8081/api/orders \
     -H 'Content-Type: application/json' \
     -d '{
       "customerId": "customer-123",
       "productId": "product-456",
       "quantity": 2,
       "unitPrice": 19.99
     }'
   ```

API trả `202 Accepted` cùng event đã được broker xác nhận. Cả hai consumer sẽ in event ra terminal riêng.

Mặc định các service kết nối tới `localhost:9092`. Có thể đổi địa chỉ broker bằng biến môi trường `KAFKA_BOOTSTRAP_SERVERS`.

## Chạy order service với Oracle DB

Order service dùng Oracle XE làm database, lưu đơn hàng và outbox event trong cùng một transaction. Hibernate tự tạo/cập nhật hai bảng `ORDER_RECORDS` và `OUTBOX_EVENTS` lần đầu khi service khởi động.

Từ máy chạy Docker, khởi động Oracle XE:

```bash
docker run -d \
  --name oracle-xe \
  -p 1521:1521 \
  -p 5500:5500 \
  -e ORACLE_PASSWORD=Oracle123 \
  gvenzl/oracle-xe:21
```

Kiểm tra container:

```bash
docker ps --filter name=oracle-xe
```

Image này cung cấp pluggable database `XEPDB1`. JDBC URL mặc định của order service là:

```text
jdbc:oracle:thin:@localhost:1521/XEPDB1
```

Chạy order service:

```bash
ORACLE_PASSWORD=Oracle123 \
OUTBOX_POLL_DELAY_MS=1000 \
  mvn -f order-service/pom.xml spring-boot:run
```

Các biến môi trường Oracle/outbox được hỗ trợ:

| Biến | Mặc định | Mô tả |
| --- | --- | --- |
| `ORACLE_JDBC_URL` | `jdbc:oracle:thin:@localhost:1521/XEPDB1` | JDBC URL |
| `ORACLE_USERNAME` | `system` | Tài khoản Oracle |
| `ORACLE_PASSWORD` | không có mặc định | Mật khẩu Oracle |
| `OUTBOX_POLL_DELAY_MS` | `1000` | Khoảng cách giữa hai lần quét outbox (ms) |
| `OUTBOX_BATCH_SIZE` | `100` | Số event tối đa xử lý trong một lần quét |
| `OUTBOX_MAX_RETRIES` | `10` | Số lần retry trước khi chuyển event sang `FAILED` |

Nếu Oracle chạy trên máy/container khác, đặt URL tương ứng:

```bash
ORACLE_JDBC_URL='jdbc:oracle:thin:@192.168.1.10:1521/XEPDB1' \
ORACLE_USERNAME='system' \
ORACLE_PASSWORD='Oracle123' \
OUTBOX_BATCH_SIZE='100' \
OUTBOX_MAX_RETRIES='10' \
  mvn -f order-service/pom.xml spring-boot:run
```

Không commit mật khẩu thật vào repository. Với production, dùng secret manager hoặc biến môi trường được cấp bởi hệ thống deploy.

Chi tiết về transactional outbox, cấu trúc bảng và kiểm tra dữ liệu xem [order-service/README.md](order-service/README.md).

## Payment service

Chạy payment service (Oracle cùng instance/schema với order-service):

```bash
ORACLE_PASSWORD=Oracle123 \
  mvn -f payment-service/pom.xml spring-boot:run
```

Payment service mặc định dùng port `8083` và Oracle XE `XEPDB1`, giống order-service. Khi nhận `OrderCreatedEvent`, service kiểm tra `eventId` trong bảng `PROCESSED_EVENTS`; payment chỉ được ghi một lần dù Kafka delivery có retry hoặc outbox publish lại.

Xem [hướng dẫn test outbox/Kafka failure và idempotency](payment-service/IDEMPOTENCY_TEST.md).
