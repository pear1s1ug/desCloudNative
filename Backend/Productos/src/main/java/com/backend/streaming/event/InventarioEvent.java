package com.backend.streaming.event;

import java.time.Instant;

/**
 * Evento del tópico nexus.inventario.eventos (key = productoId).
 * Es una "foto" del stock después del cambio: la última por producto es el estado vigente,
 * por eso el tópico usa cleanup.policy=compact.
 */
public record InventarioEvent(
        String eventoId,
        int version,
        TipoMovimiento tipo,
        Long productoId,
        String nombre,
        String categoria,
        Integer stockAnterior,
        Integer stockActual,
        Integer variacion,
        Integer stockMinimo,
        String origen,
        Instant fecha) {

    public enum TipoMovimiento { ALTA, AJUSTE, VENTA, BAJA }

    /** Copia del evento con el origen indicado (ADMIN, ORDEN#15...). */
    public InventarioEvent conOrigen(String nuevoOrigen) {
        return new InventarioEvent(eventoId, version, tipo, productoId, nombre, categoria,
                stockAnterior, stockActual, variacion, stockMinimo, nuevoOrigen, fecha);
    }
}
