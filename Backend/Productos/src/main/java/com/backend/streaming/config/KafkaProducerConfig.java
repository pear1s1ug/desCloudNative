package com.backend.streaming.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * El productor se configura completo en application.yml (spring.kafka.producer):
 * bootstrap de los 3 brokers, serializers, acks=all, idempotencia, compresión y timeouts.
 * Spring Boot crea el KafkaTemplate con esas propiedades; esta clase solo activa
 * las propiedades de los tópicos.
 */
@Configuration
@EnableConfigurationProperties(StreamingProperties.class)
public class KafkaProducerConfig {
}
