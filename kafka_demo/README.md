# Kafka Demo

Project demo sử dụng Java 17, Spring Boot và Apache Kafka để gửi và nhận message qua topic `demo`.

## Công nghệ

- Java 17
- Spring Boot 4.2.0
- Apache Kafka
- Maven Wrapper

## Cấu trúc

```text
src/main/java/com/example/kafka_demo/
├── KafkaDemoApplication.java
├── DemoProducer.java
└── DemoConsumer.java
```

- `KafkaDemoApplication`: entry point của Spring Boot application.
- `DemoProducer`: gửi 10 message vào topic `demo`.
- `DemoConsumer`: đọc message từ topic `demo` trong consumer group `java-group`.

## Yêu cầu

- Java 17 hoặc mới hơn.
- Docker để chạy Kafka local.
- Không cần cài Maven vì project đã có Maven Wrapper (`mvnw`).

Kiểm tra Java:

```bash
java -version
```

## Chạy Kafka bằng Docker

Chạy Kafka broker ở `localhost:9092`:

```bash
docker run -d --name kafka_demo_broker -p 9092:9092 \
  -e KAFKA_NODE_ID=1 \
  -e KAFKA_PROCESS_ROLES=broker,controller \
  -e KAFKA_LISTENERS=PLAINTEXT://:9092,CONTROLLER://:9093 \
  -e KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://localhost:9092 \
  -e KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER \
  -e KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT \
  -e KAFKA_CONTROLLER_QUORUM_VOTERS=1@localhost:9093 \
  -e KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
  -e KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1 \
  -e KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1 \
  -e KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS=0 \
  apache/kafka:latest
```

Kiểm tra broker:

```bash
docker exec kafka_demo_broker \
  /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 \
  --list
```

## Chạy project

Mở hai terminal và chuyển vào thư mục project:

```bash
cd kafka_demo
```

### Terminal 1: chạy Consumer

```bash
./mvnw -q org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
  -Dexec.mainClass=com.example.kafka_demo.DemoConsumer
```

Consumer sẽ subscribe topic `demo` và chờ message. Nhấn `Ctrl+C` để dừng.

### Terminal 2: chạy Producer

```bash
./mvnw -q org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
  -Dexec.mainClass=com.example.kafka_demo.DemoProducer
```

Producer gửi 10 message:

```text
key=user0 -> partition=0 offset=0
key=user1 -> partition=0 offset=1
key=user2 -> partition=0 offset=2
...
```

Consumer sẽ in:

```text
partition=0 offset=0 key=user0 value=event-0
partition=0 offset=1 key=user1 value=event-1
partition=0 offset=2 key=user2 value=event-2
...
```

## Cấu hình Kafka

Cấu hình trong `src/main/resources/application.properties`:

```properties
spring.kafka.bootstrap-servers=localhost:9092
spring.kafka.consumer.group-id=java-group
spring.kafka.consumer.auto-offset-reset=earliest
spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer
spring.kafka.producer.value-serializer=org.apache.kafka.common.serialization.StringSerializer
spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer
spring.kafka.consumer.value-deserializer=org.apache.kafka.common.serialization.StringDeserializer
```

## Build và test

Biên dịch project:

```bash
./mvnw -q -DskipTests compile
```

Chạy test:

```bash
./mvnw test
```

## Dừng Kafka

```bash
docker stop kafka_demo_broker
docker rm kafka_demo_broker
```

Nếu muốn khởi động lại container đã dừng:

```bash
docker start kafka_demo_broker
```

## Lưu ý

- Topic `demo` được Kafka tự động tạo khi producer gửi message lần đầu.
- `auto-offset-reset=earliest` giúp consumer đọc lại message cũ nếu consumer group chưa có offset.
- Consumer commit offset thủ công sau khi xử lý xong batch message.
- `acks=all` và idempotence được bật trong producer để tăng độ an toàn khi gửi message.
