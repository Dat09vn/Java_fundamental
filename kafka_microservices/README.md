# Kafka Microservices

Ví dụ event-driven gồm một `order-service` phát event `OrderCreatedEvent` lên Kafka và hai service độc lập cùng nhận event đó:

- `inventory-service`: xử lý thông tin sản phẩm và số lượng.
- `notification-service`: nhận thông tin đơn hàng để gửi thông báo.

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

2. Build toàn bộ module:

   ```bash
   mvn clean package
   ```

3. Mở ba terminal và chạy lần lượt các service:

   ```bash
   java -jar inventory-service/target/inventory-service-1.0.0.jar
   ```

   ```bash
   java -jar notification-service/target/notification-service-1.0.0.jar
   ```

   ```bash
   java -jar order-service/target/order-service-1.0.0.jar
   ```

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
