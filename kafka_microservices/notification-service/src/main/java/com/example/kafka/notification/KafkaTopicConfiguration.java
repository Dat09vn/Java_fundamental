package com.example.kafka.notification;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfiguration {

    @Bean
    NewTopic ordersCreatedDeadLetterTopic() {
        return TopicBuilder.name("orders.created-dlt")
                .partitions(3)
                .replicas(1)
                .build();
    }
}
