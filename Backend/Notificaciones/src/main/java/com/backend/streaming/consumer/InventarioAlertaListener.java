package com.backend.streaming.consumer;

import com.backend.alertas.AlertasService;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.soporte.ValidadorEventos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Grupo nexus.notificaciones sobre el tópico de inventario: detecta quiebres de stock. */
@Component
public class InventarioAlertaListener {

    private static final Logger log = LoggerFactory.getLogger(InventarioAlertaListener.class);

    private final ValidadorEventos validador;
    private final AlertasService alertas;

    public InventarioAlertaListener(ValidadorEventos validador, AlertasService alertas) {
        this.validador = validador;
        this.alertas = alertas;
    }

    @KafkaListener(
            id = "notificaciones-inventario",
            topics = "${app.streaming.topics.inventario}",
            groupId = "${app.streaming.consumer-group}",
            concurrency = "${app.streaming.concurrencia}",
            properties = "spring.json.value.default.type=com.backend.streaming.event.InventarioEvent")
    public void recibir(ConsumerRecord<String, InventarioEvent> record) {
        InventarioEvent mov = validador.validar(record.value());
        boolean reposicion = alertas.evaluarInventario(mov);
        log.debug("Movimiento de {} revisado desde {}-{}@{} (reposición: {})", mov.productoId(),
                record.topic(), record.partition(), record.offset(), reposicion);
    }
}
