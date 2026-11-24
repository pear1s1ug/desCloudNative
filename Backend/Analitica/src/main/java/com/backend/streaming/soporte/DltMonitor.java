package com.backend.streaming.soporte;

import com.backend.streaming.config.StreamingProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Alerta de mensajes fallidos: cada 30 s cuenta los mensajes de los DLT y registra un WARN si aumentan.
 * Los DLT no se consumen automáticamente: quedan disponibles para revisarlos en Kafka UI.
 * Expone el gauge nexus_kafka_dlt_mensajes{topic} para Prometheus/Grafana.
 */
@Component
public class DltMonitor implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(DltMonitor.class);

    private final AdminClient admin;
    private final Map<String, AtomicLong> mensajesPorDlt = new LinkedHashMap<>();

    public DltMonitor(KafkaAdmin kafkaAdmin, StreamingProperties props, MeterRegistry registry) {
        Map<String, Object> config = new HashMap<>(kafkaAdmin.getConfigurationProperties());
        config.put("client.id", "analitica-dlt-monitor");
        config.put("request.timeout.ms", 5000);
        config.put("default.api.timeout.ms", 8000);
        this.admin = AdminClient.create(config);
        for (String dlt : List.of(props.topics().ventasDlt(), props.topics().inventarioDlt())) {
            AtomicLong valor = new AtomicLong(0);
            mensajesPorDlt.put(dlt, valor);
            Gauge.builder("nexus.kafka.dlt.mensajes", valor, AtomicLong::get)
                    .description("Mensajes guardados en el DLT")
                    .tag("topic", dlt)
                    .register(registry);
        }
    }

    @Scheduled(fixedDelay = 30000, initialDelay = 20000)
    public void revisar() {
        mensajesPorDlt.forEach((dlt, valor) -> {
            try {
                long actual = contar(dlt);
                long anterior = valor.getAndSet(actual);
                if (actual > anterior) {
                    log.warn("[ALERTA DLT] {} tiene {} mensaje(s) ({} nuevo(s)); revisar headers kafka_dlt-exception-*",
                            dlt, actual, actual - anterior);
                }
            } catch (Exception e) {
                log.warn("No se pudo revisar {}: {}", dlt, e.getMessage());
            }
        });
    }

    private long contar(String topic) throws Exception {
        TopicDescription desc = admin.describeTopics(List.of(topic)).allTopicNames()
                .get(10, TimeUnit.SECONDS).get(topic);
        Map<TopicPartition, OffsetSpec> inicio = new HashMap<>();
        Map<TopicPartition, OffsetSpec> fin = new HashMap<>();
        desc.partitions().forEach(p -> {
            TopicPartition tp = new TopicPartition(topic, p.partition());
            inicio.put(tp, OffsetSpec.earliest());
            fin.put(tp, OffsetSpec.latest());
        });
        var desde = admin.listOffsets(inicio).all().get(10, TimeUnit.SECONDS);
        var hasta = admin.listOffsets(fin).all().get(10, TimeUnit.SECONDS);
        return inicio.keySet().stream().mapToLong(tp -> hasta.get(tp).offset() - desde.get(tp).offset()).sum();
    }

    @Override
    public void destroy() {
        admin.close();
    }
}
