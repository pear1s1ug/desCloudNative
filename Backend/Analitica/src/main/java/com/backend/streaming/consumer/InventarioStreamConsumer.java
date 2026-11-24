package com.backend.streaming.consumer;

import com.backend.analitica.service.InventarioAnaliticaService;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.soporte.EventosProcesados;
import com.backend.streaming.soporte.ReconstruccionDeEstado;
import com.backend.streaming.soporte.ValidadorEventos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Lee el tópico de inventario, valida y delega en InventarioAnaliticaService. */
@Component
public class InventarioStreamConsumer extends ReconstruccionDeEstado {

    private static final Logger log = LoggerFactory.getLogger(InventarioStreamConsumer.class);

    private final ValidadorEventos validador;
    private final EventosProcesados procesados;
    private final InventarioAnaliticaService inventario;

    public InventarioStreamConsumer(ValidadorEventos validador, EventosProcesados procesados,
                                    InventarioAnaliticaService inventario) {
        this.validador = validador;
        this.procesados = procesados;
        this.inventario = inventario;
    }

    @KafkaListener(
            id = "analitica-inventario",
            topics = "${app.streaming.topics.inventario}",
            groupId = "${app.streaming.consumer-group}",
            concurrency = "${app.streaming.concurrencia}",
            properties = "spring.json.value.default.type=com.backend.streaming.event.InventarioEvent")
    public void recibir(ConsumerRecord<String, InventarioEvent> record) {
        InventarioEvent evento = validador.validar(record.value());
        if (procesados.yaProcesado(evento.eventoId())) {
            log.info("Evento duplicado ignorado {} ({}-{}@{})", evento.eventoId(),
                    record.topic(), record.partition(), record.offset());
            return;
        }
        inventario.aplicarMovimiento(evento);
        procesados.marcarProcesado(evento.eventoId());
        log.info("Inventario producto {} ({}) {} -> stock {} desde {}-{}@{}",
                evento.productoId(), evento.nombre(), evento.tipo(), evento.stockActual(),
                record.topic(), record.partition(), record.offset());
    }
}
