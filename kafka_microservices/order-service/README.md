# Order Service Database

`order-service` dùng transactional outbox để lưu đơn hàng và event `OrderCreatedEvent` trong cùng một transaction Oracle, sau đó phát event sang Kafka bằng background publisher.

## Cấu trúc source

```text
src/main/java/com/example/kafka/orders/
├── config/          # Cấu hình Kafka
├── domain/          # Entity nghiệp vụ
├── repository/      # Repository của Order
├── service/         # Use case tạo đơn hàng
├── web/             # REST controller và request DTO
└── outbox/
    ├── domain/      # Outbox entity và trạng thái
    ├── repository/  # Repository truy cập outbox
    └── service/     # Publish, dispatch và ghi nhận lỗi
```

## Cấu trúc dữ liệu

Bảng được quản lý bởi Hibernate:

| Bảng/cột | Kiểu dữ liệu | Mô tả |
| --- | --- | --- |
| `ORDER_RECORDS` | bảng | Chứa các đơn hàng đã tạo |
| `ORDER_ID` | `VARCHAR2(36)` | Khóa chính, UUID của đơn hàng |
| `CUSTOMER_ID` | `VARCHAR2(100)` | Mã khách hàng |
| `PRODUCT_ID` | `VARCHAR2(100)` | Mã sản phẩm |
| `QUANTITY` | `NUMBER` | Số lượng |
| `TOTAL_AMOUNT` | `NUMBER(19,2)` | Tổng tiền |
| `CREATED_AT` | `TIMESTAMP WITH TIME ZONE` | Thời điểm tạo |

| Bảng/cột | Kiểu dữ liệu | Mô tả |
| --- | --- | --- |
| `OUTBOX_EVENTS` | bảng | Chứa event chờ phát sang Kafka |
| `EVENT_ID` | `VARCHAR2(36)` | Khóa chính của outbox event |
| `AGGREGATE_TYPE` | `VARCHAR2(100)` | Loại aggregate, hiện tại là `Order` |
| `AGGREGATE_ID` | `VARCHAR2(100)` | ID của đơn hàng |
| `EVENT_TYPE` | `VARCHAR2(100)` | Loại event |
| `PAYLOAD` | `CLOB` | JSON của `OrderCreatedEvent` |
| `STATUS` | `VARCHAR2(20)` | `PENDING`, `SENT` hoặc `FAILED` |
| `CREATED_AT` | `TIMESTAMP WITH TIME ZONE` | Thời điểm tạo event |
| `SENT_AT` | `TIMESTAMP WITH TIME ZONE` | Thời điểm Kafka xác nhận |
| `RETRY_COUNT` | `NUMBER` | Số lần publish thất bại |
| `LAST_ERROR` | `VARCHAR2(1000)` | Lỗi publish gần nhất |

Hibernate dùng `spring.jpa.hibernate.ddl-auto=update` nên tự tạo hai bảng lần đầu và cập nhật schema khi entity thay đổi. Không nên dùng `update` cho production; nên chuyển sang Flyway hoặc Liquibase để quản lý migration.

## Luồng transactional outbox

1. API nhận request và tạo `OrderCreatedEvent`.
2. `OrderService` lưu `ORDER_RECORDS` và `OUTBOX_EVENTS` trong cùng một transaction.
3. API trả `202 Accepted` ngay sau khi transaction commit.
4. `OutboxEventPublisher` định kỳ lấy các event `PENDING`.
5. `OutboxEventDispatcher` khóa row, deserialize payload và gửi Kafka với key là `orderId` trong payload.
6. Sau khi Kafka xác nhận, row được cập nhật thành `SENT`.
7. Nếu Kafka lỗi, `OutboxFailureRecorder` tăng `RETRY_COUNT`; event vẫn `PENDING` để retry.
8. Khi đạt `OUTBOX_MAX_RETRIES`, trạng thái chuyển thành `FAILED`.

Luồng này bảo đảm event không bị mất nếu Kafka tạm thời không sẵn sàng. Vì Kafka có thể nhận message rồi phản hồi lỗi do timeout, publisher có thể gửi lại.

Kafka key `orderId` dùng để đưa các event của cùng một order vào cùng partition; nó không phải idempotency key. Consumer nên idempotent theo `eventId`, vì một order có thể có nhiều event khác nhau. Trong implementation hiện tại, `OUTBOX_EVENTS.EVENT_ID` được tạo bằng cùng UUID với `OrderCreatedEvent.eventId`, và payment-service lưu `eventId` trong `PROCESSED_EVENTS.EVENT_ID` để bỏ qua event đã xử lý. `orderId` không được dùng làm idempotency key vì các event `OrderCreatedEvent`, `OrderConfirmedEvent`, `OrderCancelledEvent`, `OrderCompletedEvent` có thể cùng một `orderId`.

## Chạy Oracle XE

Từ máy chạy Docker:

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

Oracle XE trong image này cung cấp pluggable database `XEPDB1`. JDBC URL mặc định của service là:

```text
jdbc:oracle:thin:@localhost:1521/XEPDB1
```

## Cấu hình service

Các biến môi trường được hỗ trợ:

| Biến | Mặc định | Mô tả |
| --- | --- | --- |
| `ORACLE_JDBC_URL` | `jdbc:oracle:thin:@localhost:1521/XEPDB1` | JDBC URL |
| `ORACLE_USERNAME` | `system` | Tài khoản Oracle |
| `ORACLE_PASSWORD` | không có mặc định | Mật khẩu Oracle |
| `OUTBOX_POLL_DELAY_MS` | `1000` | Khoảng cách giữa hai lần quét outbox |
| `OUTBOX_BATCH_SIZE` | `100` | Số event tối đa xử lý trong một lần quét |
| `OUTBOX_MAX_RETRIES` | `10` | Số lần retry trước khi chuyển event sang `FAILED` |

Chạy service:

```bash
ORACLE_PASSWORD=Oracle123 \
OUTBOX_POLL_DELAY_MS=1000 \
  mvn -f order-service/pom.xml spring-boot:run
```

Nếu Oracle chạy trên máy khác hoặc container khác, đặt URL tương ứng:

```bash
ORACLE_JDBC_URL='jdbc:oracle:thin:@192.168.1.10:1521/XEPDB1' \
ORACLE_USERNAME='system' \
ORACLE_PASSWORD='Oracle123' \
OUTBOX_BATCH_SIZE='100' \
OUTBOX_MAX_RETRIES='10' \
  mvn -f order-service/pom.xml spring-boot:run
```

Không commit mật khẩu thật vào repository. Với môi trường production, dùng secret manager hoặc biến môi trường được cấp bởi hệ thống deploy.

## Kiểm tra lưu dữ liệu

Tạo đơn hàng:

```bash
curl -X POST http://localhost:8081/api/orders \
  -H 'Content-Type: application/json' \
  -d '{
    "customerId": "customer-001",
    "productId": "product-001",
    "quantity": 2,
    "unitPrice": 19.99
  }'
```

API trả `202 Accepted` và event đã lưu trong database.

Truy vấn đơn hàng và trạng thái outbox mới nhất bằng SQL*Plus:

```bash
docker exec oracle-xe bash -lc \
  "printf 'set pagesize 100\nset linesize 200\nselect o.order_id, o.customer_id, o.product_id, o.quantity, o.total_amount, e.status, e.retry_count, e.last_error from order_records o join outbox_events e on e.aggregate_id = o.order_id order by o.created_at desc fetch first 1 rows only;\nexit;\n' | sqlplus -S system/Oracle123@localhost:1521/XEPDB1"
```

## Lưu ý

- Database đã có bảng `ORDERS` từ trước không được service này sử dụng. Service dùng `ORDER_RECORDS` để tránh xung đột schema.
- Order và outbox event chỉ được commit sau khi transaction JPA hoàn tất.
- Outbox dùng `PESSIMISTIC_WRITE` khi publish để tránh hai instance xử lý cùng một event đồng thời.
- Event `FAILED` không tự retry; cần điều tra `LAST_ERROR` và chủ động retry hoặc sửa dữ liệu.
