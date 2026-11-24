package com.backend.streaming.soporte;

import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.listener.AbstractConsumerSeekAware;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Los indicadores viven en memoria. Cuando esta instancia recibe una partición por primera vez
 * (al arrancar o tras un rebalanceo), la relee desde el inicio retenido para reconstruir el estado:
 * 7 días de ventas y el último stock de cada producto (tópico compactado).
 * Los eventos ya contados se descartan por eventoId, así que releer no duplica valores.
 */
public abstract class ReconstruccionDeEstado extends AbstractConsumerSeekAware {

    private static final Logger log = LoggerFactory.getLogger(ReconstruccionDeEstado.class);

    private final Set<TopicPartition> reconstruidas = ConcurrentHashMap.newKeySet();

    @Override
    public void onPartitionsAssigned(Map<TopicPartition, Long> assignments, ConsumerSeekCallback callback) {
        super.onPartitionsAssigned(assignments, callback);
        Collection<TopicPartition> nuevas = assignments.keySet().stream().filter(reconstruidas::add).toList();
        if (!nuevas.isEmpty()) {
            log.info("Reconstruyendo estado desde el inicio de {}", nuevas);
            callback.seekToBeginning(nuevas);
        }
    }
}
