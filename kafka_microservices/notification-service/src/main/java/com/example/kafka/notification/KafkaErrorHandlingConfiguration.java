package com.example.kafka.notification;

import com.example.kafka.events.OrderCreatedEvent;
import java.util.LinkedHashMap;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.kafka.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaErrorHandlingConfiguration {
    private static final Logger log = LoggerFactory.getLogger(KafkaErrorHandlingConfiguration.class);

    @Bean
    KafkaTemplate<String, Object> deadLetterKafkaTemplate(
            KafkaProperties kafkaProperties, SslBundles sslBundles) {
        var valueSerializers = new LinkedHashMap<Class<?>, Serializer<?>>();
        valueSerializers.put(byte[].class, new ByteArraySerializer());
        valueSerializers.put(OrderCreatedEvent.class, new JsonSerializer<>());

        ProducerFactory<String, Object> producerFactory = new DefaultKafkaProducerFactory<>(
                kafkaProperties.buildProducerProperties(sslBundles),
                new StringSerializer(),
                new DelegatingByTypeSerializer(valueSerializers));
        return new KafkaTemplate<>(producerFactory);
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            @Qualifier("deadLetterKafkaTemplate") KafkaTemplate<String, Object> kafkaTemplate) {
        var recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);
        recoverer.setFailIfSendResultIsError(true);
        var errorHandler = new DefaultErrorHandler(recoverer, new FixedBackOff(1_000L, 2L));
        errorHandler.setRetryListeners(new RetryListener() {
            @Override
            public void failedDelivery(
                    ConsumerRecord<?, ?> record,
                    Exception exception,
                    int deliveryAttempt) {
                log.warn("Kafka record failed; attempt={} topic={} partition={} offset={}",
                        deliveryAttempt, record.topic(), record.partition(), record.offset(), exception);
            }

            @Override
            public void recovered(
                    ConsumerRecord<?, ?> record, Exception exception) {
                log.info("Kafka record recovered to DLQ topic={} partition={} sourceOffset={}",
                        record.topic() + "-dlt", record.partition(), record.offset());
            }

            @Override
            public void recoveryFailed(
                    ConsumerRecord<?, ?> record,
                    Exception original,
                    Exception failure) {
                log.error("Failed to publish Kafka record to DLQ; sourceTopic={} partition={} offset={}",
                        record.topic(), record.partition(), record.offset(), failure);
            }
        });
        return errorHandler;
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<Object, Object> kafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> consumerFactory,
            DefaultErrorHandler kafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<Object, Object>();
        configurer.configure(factory, consumerFactory);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        return factory;
    }
}
