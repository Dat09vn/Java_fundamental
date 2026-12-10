# Order Service Database

`order-service` dùng Spring Data JPA để lưu đơn hàng vào Oracle XE trước khi phát event `OrderCreatedEvent` lên Kafka.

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

Hibernate dùng `spring.jpa.hibernate.ddl-auto=update` nên tự tạo bảng `ORDER_RECORDS` lần đầu và cập nhật schema khi entity thay đổi. Không nên dùng `update` cho production; nên chuyển sang Flyway hoặc Liquibase để quản lý migration.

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

Chạy service:

```bash
ORACLE_PASSWORD=Oracle123 \
  mvn -f order-service/pom.xml spring-boot:run
```

Nếu Oracle chạy trên máy khác hoặc container khác, đặt URL tương ứng:

```bash
ORACLE_JDBC_URL='jdbc:oracle:thin:@192.168.1.10:1521/XEPDB1' \
ORACLE_USERNAME='system' \
ORACLE_PASSWORD='Oracle123' \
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

Truy vấn bản ghi mới nhất bằng SQL*Plus:

```bash
docker exec oracle-xe bash -lc \
  "printf 'set pagesize 100\nset linesize 200\nselect order_id, customer_id, product_id, quantity, total_amount, created_at from order_records order by created_at desc fetch first 1 rows only;\nexit;\n' | sqlplus -S system/Oracle123@localhost:1521/XEPDB1"
```

## Lưu ý

- Database đã có bảng `ORDERS` từ trước không được service này sử dụng. Service dùng `ORDER_RECORDS` để tránh xung đột schema.
- Dữ liệu chỉ được commit sau khi transaction JPA hoàn tất.
- Nếu lưu database thành công nhưng gửi Kafka thất bại, dữ liệu vẫn tồn tại trong Oracle. Với yêu cầu exactly-once giữa database và Kafka, cần bổ sung transactional outbox.
