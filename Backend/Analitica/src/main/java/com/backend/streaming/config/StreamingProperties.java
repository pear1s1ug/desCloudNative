package com.backend.streaming.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Tópicos, grupo y reintentos del consumidor (bloque app.streaming de application.yml). */
@ConfigurationProperties(prefix = "app.streaming")
public record StreamingProperties(
        Topics topics,
        String consumerGroup,
        int concurrencia,
        Reintentos reintentos) {

    public record Topics(String ventas, String inventario, String ventasDlt, String inventarioDlt) {}

    /** Backoff exponencial: intervalo inicial, multiplicador y cantidad máxima de reintentos. */
    public record Reintentos(long intervaloInicialMs, double multiplicador, int maximo) {}
}
