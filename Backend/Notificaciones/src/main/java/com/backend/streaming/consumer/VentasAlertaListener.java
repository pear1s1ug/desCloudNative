package com.backend.streaming.consumer;

import com.backend.alertas.AlertasService;
import com.backend.streaming.event.VentaEvent;
import com.backend.streaming.soporte.ValidadorEventos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Grupo nexus.notificaciones sobre el tópico de ventas. Es un grupo distinto de nexus.analitica:
 * cada grupo recibe todos los eventos y avanza con sus propios offsets (publicación/suscripción).
 */
@Component
public class VentasAlertaListener {

    private static final Logger log = LoggerFactory.getLogger(VentasAlertaListener.class);

    private final ValidadorEventos validador;
    private final AlertasService alertas;

    public VentasAlertaListener(ValidadorEventos validador, AlertasService alertas) {
        this.validador = validador;
        this.alertas = alertas;
    }

    @KafkaListener(
            id = "notificaciones-ventas",
            topics = "${app.streaming.topics.ventas}",
            groupId = "${app.streaming.consumer-group}",
            concurrency = "${app.streaming.concurrencia}",
            properties = "spring.json.value.default.type=com.backend.streaming.event.VentaEvent")
    public void recibir(ConsumerRecord<String, VentaEvent> record) {
        VentaEvent venta = validador.validar(record.value());
        boolean alerta = alertas.evaluarVenta(venta);
        log.debug("Venta #{} revisada desde {}-{}@{} (alerta: {})", venta.ordenId(),
                record.topic(), record.partition(), record.offset(), alerta);
    }
}
