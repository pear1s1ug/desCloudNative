package com.backend.streaming;

import com.backend.analitica.service.InventarioAnaliticaService;
import com.backend.analitica.service.VentasAnaliticaService;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integración con un broker Kafka embebido (3 particiones por tópico):
 * evento válido -> indicadores; inválido, JSON corrupto o falla persistente -> DLT con headers.
 */
@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.listener.auto-startup=true",
        "app.streaming.reintentos.intervalo-inicial-ms=50"
})
@EmbeddedKafka(partitions = 3, topics = {
        "nexus.ventas.eventos", "nexus.inventario.eventos",
        "nexus.ventas.eventos.DLT", "nexus.inventario.eventos.DLT"})
class ConsumidoresKafkaIntegrationTest {

    @Autowired private EmbeddedKafkaBroker broker;
    @Autowired private VentasAnaliticaService ventas;
    @Autowired private InventarioAnaliticaService inventario;

    private KafkaTemplate<String, String> productor;
    private Consumer<String, String> lectorDlt;

    @BeforeEach
    void setUp() {
        productor = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                KafkaTestUtils.producerProps(broker), new StringSerializer(), new StringSerializer()));
        Map<String, Object> props = KafkaTestUtils.consumerProps(broker, "test-dlt-" + UUID.randomUUID(), false);
        props.put("auto.offset.reset", "earliest");
        lectorDlt = new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), new StringDeserializer())
                .createConsumer();
        broker.consumeFromAllEmbeddedTopics(lectorDlt);
    }

    @AfterEach
    void tearDown() {
        lectorDlt.close();
    }

    @Test
    void ventaValida_actualizaIndicadores() {
        long antes = ventas.resumen().ordenes();
        productor.send("nexus.ventas.eventos", "100", venta("100", "Teclado", 89990));
        await().atMost(Duration.ofSeconds(15)).until(() -> ventas.resumen().ordenes() == antes + 1);
    }

    @Test
    void inventarioValido_abreAlertaDeQuiebre() {
        productor.send("nexus.inventario.eventos", "55", """
                {"eventoId":"%s","version":1,"tipo":"VENTA","productoId":55,"nombre":"Silla","categoria":"Sillas",
                 "stockAnterior":1,"stockActual":0,"variacion":-1,"stockMinimo":5,"origen":"ORDEN#1",
                 "fecha":"2026-11-20T15:00:00Z"}""".formatted(UUID.randomUUID()));
        await().atMost(Duration.ofSeconds(15)).until(() -> inventario.resumen().quiebres() >= 1);
    }

    @Test
    void eventoInvalido_vaDirectoAlDlt_sinReintentos() {
        productor.send("nexus.ventas.eventos", "200", """
                {"eventoId":"%s","version":1,"tipo":"VENTA_REGISTRADA","ordenId":200,"items":[],
                 "unidades":0,"total":0,"fecha":"2026-11-20T15:00:00Z"}""".formatted(UUID.randomUUID()));
        ConsumerRecord<String, String> dlt = leerDlt("nexus.ventas.eventos.DLT", "200");
        assertThat(header(dlt, "kafka_dlt-exception-cause-fqcn")).contains("EventoInvalidoException");
        assertThat(header(dlt, "kafka_dlt-original-topic")).isEqualTo("nexus.ventas.eventos");
    }

    @Test
    void jsonCorrupto_noBloqueaLaParticion_yVaAlDlt() {
        productor.send("nexus.inventario.eventos", "300", "{esto no es json");
        ConsumerRecord<String, String> dlt = leerDlt("nexus.inventario.eventos.DLT", "300");
        assertThat(dlt.value()).isEqualTo("{esto no es json");
        assertThat(header(dlt, "kafka_dlt-exception-fqcn")).contains("DeserializationException");
    }

    @Test
    void fallaPersistente_seReintentaYTerminaEnElDlt() {
        productor.send("nexus.ventas.eventos", "400", venta("400", "Mouse #falla", 10000));
        ConsumerRecord<String, String> dlt = leerDlt("nexus.ventas.eventos.DLT", "400");
        assertThat(header(dlt, "kafka_dlt-exception-message")).contains("falla simulada");
    }

    private ConsumerRecord<String, String> leerDlt(String topic, String key) {
        long limite = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < limite) {
            for (ConsumerRecord<String, String> r : KafkaTestUtils.getRecords(lectorDlt, Duration.ofSeconds(2))) {
                if (r.topic().equals(topic) && key.equals(r.key())) {
                    return r;
                }
            }
        }
        throw new AssertionError("No llegó el mensaje con key " + key + " a " + topic);
    }

    private static String header(ConsumerRecord<String, String> r, String nombre) {
        return new String(r.headers().lastHeader(nombre).value(), StandardCharsets.UTF_8);
    }

    private static String venta(String ordenId, String producto, double precio) {
        return """
                {"eventoId":"%s","version":1,"tipo":"VENTA_REGISTRADA","ordenId":%s,"usuarioOid":"oid",
                 "items":[{"productoId":1,"nombre":"%s","categoria":"Periféricos","cantidad":1,
                           "precioUnitario":%s,"subtotal":%s}],
                 "unidades":1,"total":%s,"canal":"WEB","fecha":"2026-11-20T15:00:00Z"}"""
                .formatted(UUID.randomUUID(), ordenId, producto, precio, precio, precio);
    }
}
