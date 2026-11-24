package com.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

/**
 * Tópicos del sistema con sus parámetros de administración (bloque app.kafka de application.yml).
 * Al arrancar, KafkaAdmin los crea si no existen y ajusta sus configuraciones si cambiaron.
 */
@ConfigurationProperties(prefix = "app.kafka")
public record TopicosProperties(List<Topico> topicos) {

    public record Topico(
            String nombre,
            int particiones,
            short replicas,
            String proposito,
            Map<String, String> configuraciones) {}
}
