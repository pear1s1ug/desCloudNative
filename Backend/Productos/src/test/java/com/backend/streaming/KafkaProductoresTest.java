package com.backend.streaming;

import com.backend.streaming.config.StreamingProperties;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.event.VentaEvent;
import com.backend.streaming.producer.KafkaEventSender;
import com.backend.streaming.producer.KafkaInventarioStreamPublisher;
import com.backend.streaming.producer.KafkaVentaStreamPublisher;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Los productores envían cada evento al tópico correcto, con la key de partición esperada. */
class KafkaProductoresTest {

    private static final StreamingProperties PROPS = new StreamingProperties(
            new StreamingProperties.Topics("nexus.ventas.eventos", "nexus.inventario.eventos"), 5);

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> template = mock(KafkaTemplate.class);
    private final KafkaEventSender sender = new KafkaEventSender(template);

    @Test
    @SuppressWarnings("unchecked")
    void venta_vaAlTopicoDeVentas_conKeyOrdenId() {
        when(template.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());
        VentaEvent venta = new VentaEvent("e-1", 1, VentaEvent.TIPO, 15L, "oid", List.of(
                new VentaEvent.Item(1L, "Teclado", "Periféricos", 2, 10.0, 20.0)), 2, 20.0, "WEB", Instant.now());

        new KafkaVentaStreamPublisher(sender, PROPS).ventaRegistrada(venta);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(captor.capture());
        ProducerRecord<String, Object> record = captor.getValue();
        assertThat(record.topic()).isEqualTo("nexus.ventas.eventos");
        assertThat(record.key()).isEqualTo("15");
        assertThat(new String(record.headers().lastHeader("tipo-evento").value(), StandardCharsets.UTF_8))
                .isEqualTo("VENTA_REGISTRADA");
    }

    @Test
    @SuppressWarnings("unchecked")
    void inventario_vaAlTopicoDeInventario_conKeyProductoId() {
        when(template.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());
        InventarioEvent mov = new InventarioEvent("e-2", 1, InventarioEvent.TipoMovimiento.VENTA, 7L, "Mouse",
                "Periféricos", 5, 3, -2, 5, "ORDEN#15", Instant.now());

        new KafkaInventarioStreamPublisher(sender, PROPS).movimiento(mov);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(captor.capture());
        assertThat(captor.getValue().topic()).isEqualTo("nexus.inventario.eventos");
        assertThat(captor.getValue().key()).isEqualTo("7");
    }

    @Test
    @SuppressWarnings("unchecked")
    void kafkaCaido_noRompeLaPeticion() {
        when(template.send(any(ProducerRecord.class))).thenThrow(new RuntimeException("Timeout esperando metadata"));
        InventarioEvent mov = new InventarioEvent("e-3", 1, InventarioEvent.TipoMovimiento.ALTA, 8L, "Silla",
                "Sillas", 0, 10, 10, 5, "ADMIN", Instant.now());

        new KafkaInventarioStreamPublisher(sender, PROPS).movimiento(mov); // no lanza excepción
    }

    @Test
    void serializer_produceElJsonDelContrato_sinHeadersDeTipo() {
        try (JacksonJsonSerializer<Object> serializer = new JacksonJsonSerializer<>()) {
            serializer.configure(Map.of("spring.json.add.type.headers", false), false);
            InventarioEvent mov = new InventarioEvent("e-4", 1, InventarioEvent.TipoMovimiento.VENTA, 7L, "Mouse",
                    "Periféricos", 5, 3, -2, 5, "ORDEN#15", Instant.parse("2026-11-20T15:00:00Z"));
            String json = new String(serializer.serialize("nexus.inventario.eventos", mov), StandardCharsets.UTF_8);
            assertThat(json)
                    .contains("\"tipo\":\"VENTA\"")
                    .contains("\"stockActual\":3")
                    .contains("\"variacion\":-2")
                    .contains("\"fecha\":\"2026-11-20T15:00:00Z\"");
        }
    }
}
