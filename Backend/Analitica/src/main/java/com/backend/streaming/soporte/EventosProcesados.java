package com.backend.streaming.soporte;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Idempotencia del consumidor: recuerda los últimos eventoId procesados.
 * Kafka entrega "al menos una vez" (por ejemplo, tras un rebalanceo antes del commit del offset),
 * así que un mismo evento puede llegar dos veces y no debe sumarse dos veces a las métricas.
 */
@Component
public class EventosProcesados {

    private static final int CAPACIDAD = 50_000;

    private final Set<String> ids = Collections.newSetFromMap(Collections.synchronizedMap(
            new LinkedHashMap<>(1024, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > CAPACIDAD;
                }
            }));

    public boolean yaProcesado(String eventoId) {
        return ids.contains(eventoId);
    }

    /** Se llama solo después de procesar con éxito: si el proceso falla, el reintento no se descarta. */
    public void marcarProcesado(String eventoId) {
        ids.add(eventoId);
    }
}
