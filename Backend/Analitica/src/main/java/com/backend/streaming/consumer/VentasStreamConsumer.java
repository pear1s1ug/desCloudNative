package com.backend.streaming.consumer;

import com.backend.analitica.service.VentasAnaliticaService;
import com.backend.streaming.event.VentaEvent;
import com.backend.streaming.soporte.EventosProcesados;
import com.backend.streaming.soporte.ReconstruccionDeEstado;
import com.backend.streaming.soporte.ValidadorEventos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Infraestructura de mensajería: lee el tópico de ventas, valida y delega en el dominio.
 * No contiene reglas de negocio; el cálculo de indicadores está en VentasAnaliticaService.
 * concurrency = 3: un hilo por partición dentro de esta instancia.
 */
@Component
public class VentasStreamConsumer extends ReconstruccionDeEstado {

    private static final Logger log = LoggerFactory.getLogger(VentasStreamConsumer.class);

    private final ValidadorEventos validador;
    private final EventosProcesados procesados;
    private final VentasAnaliticaService ventas;

    public VentasStreamConsumer(ValidadorEventos validador, EventosProcesados procesados,
                                VentasAnaliticaService ventas) {
        this.validador = validador;
        this.procesados = procesados;
        this.ventas = ventas;
    }

    @KafkaListener(
            id = "analitica-ventas",
            topics = "${app.streaming.topics.ventas}",
            groupId = "${app.streaming.consumer-group}",
            concurrency = "${app.streaming.concurrencia}",
            properties = "spring.json.value.default.type=com.backend.streaming.event.VentaEvent")
    public void recibir(ConsumerRecord<String, VentaEvent> record) {
        VentaEvent evento = validador.validar(record.value());
        if (procesados.yaProcesado(evento.eventoId())) {
            log.info("Evento duplicado ignorado {} ({}-{}@{})", evento.eventoId(),
                    record.topic(), record.partition(), record.offset());
            return;
        }
        ventas.registrarVenta(evento, record.partition(), record.offset());
        procesados.marcarProcesado(evento.eventoId());
        log.info("Venta orden #{} procesada desde {}-{}@{}: {} unidades, total ${}",
                evento.ordenId(), record.topic(), record.partition(), record.offset(),
                evento.unidades(), evento.total());
    }
}
