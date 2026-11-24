package com.backend.config;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

import java.util.HashMap;
import java.util.Map;

@Configuration
@EnableConfigurationProperties(TopicosProperties.class)
public class KafkaAdminConfig {

    /**
     * Declaración de los tópicos del sistema a partir de application.yml.
     * spring.kafka.admin.modify-topic-configs=true hace que la configuración del archivo
     * sea la fuente de verdad: si alguien cambia retention.ms a mano, se corrige al reiniciar.
     */
    @Bean
    public KafkaAdmin.NewTopics topicosDelSistema(TopicosProperties props) {
        return new KafkaAdmin.NewTopics(props.topicos().stream()
                .map(t -> TopicBuilder.name(t.nombre())
                        .partitions(t.particiones())
                        .replicas(t.replicas())
                        .configs(t.configuraciones() == null ? Map.of() : t.configuraciones())
                        .build())
                .toArray(NewTopic[]::new));
    }

    /** Cliente de administración que usa el servicio para las operaciones de la API. */
    @Bean(destroyMethod = "close")
    public AdminClient adminClient(KafkaAdmin kafkaAdmin) {
        Map<String, Object> config = new HashMap<>(kafkaAdmin.getConfigurationProperties());
        config.put(AdminClientConfig.CLIENT_ID_CONFIG, "kafkaadmin-api");
        config.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, 10000);
        config.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, 15000);
        return AdminClient.create(config);
    }
}
