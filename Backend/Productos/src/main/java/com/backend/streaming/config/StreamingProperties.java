package com.backend.streaming.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Nombres de los tópicos Kafka (bloque app.streaming de application.yml).
 * Igual que con RabbitMQ, en el código no se escriben nombres a mano.
 */
@ConfigurationProperties(prefix = "app.streaming")
public record StreamingProperties(Topics topics, int stockMinimo) {

    public record Topics(String ventas, String inventario) {}
}
