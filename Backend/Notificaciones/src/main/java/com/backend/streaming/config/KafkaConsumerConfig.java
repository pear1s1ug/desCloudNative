package com.backend.streaming.config;

import com.backend.streaming.soporte.EventoInvalidoException;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Manejo de errores de los consumidores Kafka.
 * El resto del consumidor (deserializers, grupo, concurrencia, offsets) está en application.yml.
 *
 *  - Error transitorio: se reintenta con backoff exponencial (1 s, 2 s, 4 s) sin bloquear la partición
 *    más de lo necesario; al agotar los intentos el mensaje va al DLT del tópico.
 *  - Evento inválido o JSON que no se puede leer: no se reintenta, va directo al DLT.
 *  - El DLT conserva la partición de origen y los headers kafka_dlt-* con la excepción,
 *    el tópico, la partición y el offset originales.
 */
@Configuration
@EnableKafka
@EnableConfigurationProperties(StreamingProperties.class)
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    /**
     * Template exclusivo del DLT: publica objetos como JSON y, si el mensaje original no se pudo
     * deserializar, publica los bytes originales tal cual (para analizarlos después).
     */
    @Bean
    public KafkaTemplate<Object, Object> dltKafkaTemplate(KafkaProperties kafkaProperties) {
        Map<String, Object> config = new LinkedHashMap<>(kafkaProperties.buildProducerProperties());
        config.put(ProducerConfig.CLIENT_ID_CONFIG, "notificaciones-dlt");
        Map<Class<?>, org.apache.kafka.common.serialization.Serializer<?>> porTipo = new LinkedHashMap<>();
        porTipo.put(byte[].class, new ByteArraySerializer());
        porTipo.put(Object.class, new JacksonJsonSerializer<>());
        DefaultKafkaProducerFactory<Object, Object> factory = new DefaultKafkaProducerFactory<>(
                config, castSerializer(new StringSerializer()),
                castSerializer(new DelegatingByTypeSerializer(porTipo, true)));
        return new KafkaTemplate<>(factory);
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> dltKafkaTemplate,
                                                 StreamingProperties props) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(dltKafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", record.partition()));

        StreamingProperties.Reintentos r = props.reintentos();
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(r.maximo());
        backOff.setInitialInterval(r.intervaloInicialMs());
        backOff.setMultiplier(r.multiplicador());
        backOff.setMaxInterval(r.intervaloInicialMs() * 8);

        DefaultErrorHandler handler = new DefaultErrorHandler((record, ex) -> {
            Throwable causa = causaRaiz(ex);
            log.error("[DLT] {}-{}@{} key={} enviado a {}.DLT: {} ({})",
                    record.topic(), record.partition(), record.offset(), record.key(), record.topic(),
                    causa.getMessage(), causa.getClass().getSimpleName());
            recoverer.accept(record, ex);
        }, backOff);
        // Errores de datos: reintentar no sirve (DeserializationException ya viene excluida por defecto)
        handler.addNotRetryableExceptions(EventoInvalidoException.class);
        handler.setRetryListeners((record, ex, intento) ->
                log.warn("Intento {} fallido de {}-{}@{} key={}: {}", intento,
                        record.topic(), record.partition(), record.offset(), record.key(),
                        causaRaiz(ex).getMessage()));
        return handler;
    }

    private static Throwable causaRaiz(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t;
    }

    @SuppressWarnings("unchecked")
    private static <T> org.apache.kafka.common.serialization.Serializer<T> castSerializer(
            org.apache.kafka.common.serialization.Serializer<?> s) {
        return (org.apache.kafka.common.serialization.Serializer<T>) s;
    }
}
