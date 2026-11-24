package com.backend.streaming.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Tópicos, grupo, reintentos y umbrales de alerta (bloque app.streaming de application.yml). */
@ConfigurationProperties(prefix = "app.streaming")
public record StreamingProperties(
        Topics topics,
        String consumerGroup,
        int concurrencia,
        Reintentos reintentos,
        double umbralAltoMonto) {

    public record Topics(String ventas, String inventario) {}

    public record Reintentos(long intervaloInicialMs, double multiplicador, int maximo) {}
}
