package com.backend.streaming.producer;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Envío común a los dos tópicos.
 * - Si hay una transacción de base de datos abierta, el evento se envía después del commit:
 *   así nunca se publica una venta o un stock que terminó en rollback.
 * - El envío es asíncrono: el resultado (partición y offset, o el error) queda en el log.
 * - Un fallo de Kafka no rompe la petición del usuario (el productor ya reintenta solo).
 */
@Component
public class KafkaEventSender {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventSender.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaEventSender(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void enviar(String topic, String key, Object evento, String tipo) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enviarAhora(topic, key, evento, tipo);
                }
            });
        } else {
            enviarAhora(topic, key, evento, tipo);
        }
    }

    private void enviarAhora(String topic, String key, Object evento, String tipo) {
        ProducerRecord<String, Object> record = new ProducerRecord<>(topic, key, evento);
        record.headers().add("tipo-evento", tipo.getBytes());
        try {
            kafkaTemplate.send(record).whenComplete((resultado, error) -> {
                if (error == null) {
                    log.info("Evento {} publicado en {} (key {}) -> partición {} offset {}",
                            tipo, topic, key,
                            resultado.getRecordMetadata().partition(),
                            resultado.getRecordMetadata().offset());
                } else {
                    log.error("No se pudo publicar el evento {} en {} (key {}): {}",
                            tipo, topic, key, error.getMessage());
                }
            });
        } catch (RuntimeException e) {
            // Sin metadata del clúster (brokers caídos) el envío falla antes de ser asíncrono
            log.error("Kafka no disponible, evento {} en {} (key {}) no enviado: {}",
                    tipo, topic, key, e.getMessage());
        }
    }
}
