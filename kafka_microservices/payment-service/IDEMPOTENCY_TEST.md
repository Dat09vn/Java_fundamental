# Test outbox/Kafka success but outbox database update failure

Guide này mô phỏng tình huống Kafka đã nhận event thành công nhưng transaction cập nhật `OUTBOX_EVENTS` trong `order-service` thất bại. Publisher có thể gửi lại event; `payment-service` phải xử lý delivery trùng bằng `eventId`.

## Điều kiện

- Kafka đang chạy.
- Oracle XE đang chạy và dùng chung database/schema được cấu hình cho `order-service` và `payment-service`.
- `order-service` đang chạy.
- `payment-service` đang chạy.
- Hai service kết nối cùng Kafka broker và cùng Oracle instance/schema.

Ví dụ khởi động Kafka:

```bash
cd kafka_microservices
docker compose up -d
```

Ví dụ khởi động payment service:

```bash
cd kafka_microservices
ORACLE_PASSWORD=Oracle123 \
  mvn -f payment-service/pom.xml spring-boot:run
```

Ví dụ khởi động order service:

```bash
cd kafka_microservices
ORACLE_PASSWORD=Oracle123 \
OUTBOX_POLL_DELAY_MS=2000 \
OUTBOX_MAX_RETRIES=20 \
  mvn -f order-service/pom.xml spring-boot:run
```

Nếu Oracle chạy ở host/container khác hoặc dùng credential khác, truyền `ORACLE_JDBC_URL`, `ORACLE_USERNAME` và `ORACLE_PASSWORD` tương ứng.

## 1. Tạo trigger chặn cập nhật trạng thái SENT

Trigger dưới đây chặn update `STATUS='SENT'` trên `OUTBOX_EVENTS`, mô phỏng lỗi DB sau khi Kafka đã xác nhận publish.

Lệnh sau giả định container Oracle tên `oracle-xe`:

```bash
docker exec -i oracle-xe bash -lc \
  "sqlplus -S system/Oracle123@//localhost:1521/XEPDB1" <<'SQL'
CREATE OR REPLACE TRIGGER BLOCK_OUTBOX_SENT
BEFORE UPDATE OF STATUS ON OUTBOX_EVENTS
FOR EACH ROW
WHEN (NEW.STATUS = 'SENT')
BEGIN
    RAISE_APPLICATION_ERROR(
        -20001,
        'Forced OUTBOX_EVENTS SENT update failure');
END;
/
exit;
SQL
```

Kiểm tra trigger:

```bash
docker exec -i oracle-xe bash -lc \
  "sqlplus -S system/Oracle123@//localhost:1521/XEPDB1" <<'SQL'
SELECT trigger_name, status
FROM user_triggers
WHERE trigger_name = 'BLOCK_OUTBOX_SENT';
exit;
SQL
```

> Chỉ dùng trigger này trong môi trường test. Xóa trigger ngay sau test.

## 2. Tạo đơn hàng

Gọi order API:

```bash
curl -X POST http://localhost:8081/api/orders \
  -H 'Content-Type: application/json' \
  -d '{
    "customerId": "customer-idempotency-test",
    "productId": "product-idempotency-test",
    "quantity": 2,
    "unitPrice": 19.99
  }'
```

Luồng mong đợi:

1. `order-service` lưu order và outbox event trong một transaction.
2. Outbox publisher gửi event lên Kafka và nhận xác nhận thành công.
3. Dispatcher đặt entity trạng thái `SENT`.
4. Transaction/JPA flush commit gặp lỗi do trigger Oracle.
5. Outbox publisher ghi nhận failure/retry.
6. Vì Kafka có thể đã nhận event, publisher retry có thể gửi lại cùng event.
7. `payment-service` nhận duplicate và bỏ qua theo `eventId`.

## 3. Quan sát log

Payment service mong đợi có ít nhất một dòng payment thành công:

```text
Payment completed: eventId=... order=... amount=...
```

Nếu publisher gửi lại event, có thể thấy:

```text
Duplicate order-created event ignored: eventId=...
```

Order service có thể log publish failure tương tự:

```text
Failed to publish outbox event ...
Could not publish outbox event ...
```

Nếu không thấy duplicate log, cần kiểm tra publisher đã retry, Kafka delivery có offset commit đúng và payment consumer đang chạy.

## 4. Kiểm tra Oracle

Outbox:

```sql
SELECT event_id,
       aggregate_id,
       status,
       retry_count,
       last_error
FROM outbox_events
ORDER BY created_at DESC
FETCH FIRST 5 ROWS ONLY;
```

Trong lúc trigger còn hoạt động, event không nên chuyển thành `SENT`. Có thể là `PENDING` hoặc `FAILED` tùy số retry và `OUTBOX_MAX_RETRIES`.

Payment:

```sql
SELECT payment_id, order_id, amount, status
FROM payment_records
ORDER BY created_at DESC;

SELECT event_id, processed_at
FROM processed_events
ORDER BY processed_at DESC;
```

Với một outbox event được gửi nhiều lần:

- `PAYMENT_RECORDS` phải có tối đa một payment cho event tương ứng.
- `PROCESSED_EVENTS` phải có một row cho `eventId`.
- Không sử dụng `eventId` từ payload để lưu payment sẽ làm kết quả duplicate khó kiểm chứng.

## 5. Dọn trigger

Sau khi quan sát, xóa trigger:

```bash
docker exec -i oracle-xe bash -lc \
  "sqlplus -S system/Oracle123@//localhost:1521/XEPDB1" <<'SQL'
DROP TRIGGER BLOCK_OUTBOX_SENT;
exit;
SQL
```

Sau đó publisher có thể cập nhật event `PENDING` thành `SENT`. Payment có thể nhận thêm duplicate nhưng consumer idempotent phải tiếp tục bỏ qua.

Nếu event đã chuyển `FAILED`, publisher hiện tại không tự retry `FAILED`. Cập nhật thủ công chỉ trong test:

```sql
UPDATE outbox_events
SET status = 'PENDING',
    last_error = NULL
WHERE event_id = '<EVENT_ID>';
COMMIT;
```

Thay `<EVENT_ID>` bằng `EVENT_ID` cần test rồi chờ publisher quét lại.

## 6. Điều kiện pass

Test pass nếu:

- Payment consumer nhận event ít nhất một lần.
- Trigger chặn update outbox thành `SENT`.
- Publisher retry gửi lại event.
- `PROCESSED_EVENTS` có đúng một row cho `eventId`.
- `PAYMENT_RECORDS` có đúng một payment cho event tương ứng.
- Không tạo payment trùng dù có nhiều delivery.
- Sau drop trigger, retry của event `PENDING` có thể cập nhật thành `SENT`.

## Lưu ý về idempotency

`existsById(eventId)` trong `OrderCreatedListener` là fast-path để bỏ duplicate. Nó không thay thế database unique constraint/race protection:

- `PROCESSED_EVENTS.EVENT_ID` nên có primary key hoặc unique constraint.
- `PAYMENT_RECORDS.PAYMENT_ID` hoặc unique key theo event/payment nên ngăn ghi trùng ở database.
- Khi hai delivery chạy đồng thời, cả hai có thể cùng thấy chưa có processed event. Database constraint và transaction quyết định kết quả; delivery thất bại có thể được retry và delivery tiếp theo được bỏ qua.
- Với exactly-once về mặt nghiệp vụ, cần xem xét atomic transaction/inbox record và các chiến lược xử lý concurrency phù hợp với database.
