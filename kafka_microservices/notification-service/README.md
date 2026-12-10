# Notification Service: Retry và DLQ

Tài liệu này mô tả luồng xử lý lỗi của `notification-service` và cách kiểm thử với Kafka đang chạy từ thư mục gốc `kafka_microservices`.

## Luồng xử lý

1. Consumer đọc event từ `orders.created`.
2. `ErrorHandlingDeserializer` chuyển JSON thành `OrderCreatedEvent`. Default type được cấu hình để đọc cả message JSON không có Spring type header.
3. Nếu listener xử lý lỗi, `DefaultErrorHandler` chờ 1 giây rồi thử lại tối đa 2 lần. Tổng cộng có tối đa 3 lần giao message: lần đầu và 2 lần retry.
4. Nếu vẫn lỗi, `DeadLetterPublishingRecoverer` gửi record sang topic mặc định của Spring Kafka: `orders.created-dlt`, cùng partition với topic nguồn.
5. Producer DLQ hỗ trợ cả event đã deserialize và payload bytes gốc của message deserialize lỗi. Nếu gửi DLQ thất bại, lỗi được ghi log thay vì bị bỏ qua.

`KafkaErrorHandlingConfiguration` gắn error handler vào listener container factory và ghi log cho mỗi lần thất bại, khi recover, hoặc khi publish DLQ lỗi. `KafkaTopicConfiguration` khai báo `orders.created-dlt` với 3 partitions.

## Bật chế độ kiểm thử retry

Listener có test hook chỉ kích hoạt khi:

- `notification.retry-test.enabled=true`
- event có `orderId` chính xác là `retry-test`

Khi bật, listener cố ý ném `IllegalStateException` cho event đó ở mọi lần giao, để kiểm tra retry và DLQ. Cờ này mặc định là `false`, nên event bình thường không bị ảnh hưởng.

## Chuẩn bị và chạy

Từ thư mục gốc `kafka_microservices`:

1. Khởi động Kafka, rồi cài parent POM và module dùng chung `event-contract` vào Maven local repository (chỉ cần làm một lần, hoặc khi các POM/module này thay đổi):

   ```bash
   docker compose up -d kafka
   mvn -N install
   mvn -pl event-contract install -DskipTests
   ```

2. Chạy notification-service với test hook bật:

   ```bash
   mvn -f notification-service/pom.xml spring-boot:run \
   -Dspring-boot.run.arguments=--notification.retry-test.enabled=true
   ```

  Để chạy bình thường, bỏ tham số `-Dspring-boot.run.arguments=...`.

  `spring-boot:run` biên dịch và chạy trực tiếp, không đóng gói executable JAR. Maven vẫn tạo các file trung gian trong `target/`; những file này được Git bỏ qua.

3. Mở terminal khác để theo dõi DLQ:

   ```bash
   docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
     --bootstrap-server localhost:9092 \
     --topic orders.created-dlt \
     --from-beginning \
     --property print.key=true \
     --property print.partition=true \
     --property print.offset=true
   ```

   Consumer sẽ chờ message. `--from-beginning` cũng hiển thị record cũ trong topic nếu có.

## Test cases

### 1. Xử lý thành công

Gửi JSON hợp lệ:

```bash
printf 'manual-ok:{"orderId":"ok-101","customerId":"cust-01","productId":"prod-01","quantity":1,"totalAmount":12.50,"createdAt":"2026-12-09T12:00:00Z"}\n' \
  | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
      --bootstrap-server localhost:9092 \
      --topic orders.created \
      --property parse.key=true \
      --property key.separator=:
```

Mong đợi: notification-service ghi log `Notification: order=ok-101...`; message không xuất hiện trong DLQ.

### 2. JSON sai định dạng: chuyển thẳng vào DLQ

Gửi payload không phải JSON:

```bash
printf 'manual-bad:not-json\n' \
  | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
      --bootstrap-server localhost:9092 \
      --topic orders.created \
      --property parse.key=true \
      --property key.separator=:
```

Mong đợi: log có lỗi deserialize và `Kafka record recovered to DLQ topic=orders.created-dlt`. Consumer DLQ hiển thị key `manual-bad`, payload `not-json`.

Spring Kafka mặc định xem lỗi deserialize là không retryable, vì retry một payload sai định dạng thường không làm nó hợp lệ. Vì vậy case này chuyển DLQ sau lần lỗi đầu tiên.

### 3. Listener lỗi: retry 2 lần rồi chuyển DLQ

Khi service đang chạy với test hook bật, gửi event hợp lệ nhưng dùng `orderId=retry-test`:

```bash
printf 'retry-test:{"orderId":"retry-test","customerId":"cust-test","productId":"prod-test","quantity":1,"totalAmount":1.00,"createdAt":"2026-12-09T12:00:00Z"}\n' \
  | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
      --bootstrap-server localhost:9092 \
      --topic orders.created \
      --property parse.key=true \
      --property key.separator=:
```

Mong đợi:

- Notification terminal ghi `Kafka record failed` với `attempt=1`, `attempt=2`, rồi `attempt=3`, cách nhau khoảng 1 giây.
- Sau lần cuối, log ghi record được recover vào `orders.created-dlt`.
- Consumer DLQ hiển thị event có key `retry-test`.

## Lưu ý về topic cũ

Các lần thử trước có thể đã tạo record trong `orders.created.DLT` hoặc `orders.created-dlt`. Cấu hình hiện tại chỉ gửi record mới tới `orders.created-dlt`; Kafka không tự chuyển record giữa hai topic.
