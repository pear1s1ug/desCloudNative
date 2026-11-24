package com.backend.service;

import com.backend.model.ProductoModel;
import com.backend.streaming.event.InventarioEvent;

import java.time.Instant;
import java.util.UUID;

/** Arma los eventos de inventario a partir del producto (stock antes y después del cambio). */
final class InventarioEventos {

    static final int STOCK_MINIMO = 5;

    private InventarioEventos() {}

    static InventarioEvent movimiento(InventarioEvent.TipoMovimiento tipo, ProductoModel p,
                                      Integer stockAnterior, String origen) {
        Integer actual = tipo == InventarioEvent.TipoMovimiento.BAJA ? 0 : p.getStock();
        Integer anterior = stockAnterior == null ? 0 : stockAnterior;
        return new InventarioEvent(
                UUID.randomUUID().toString(), 1, tipo,
                p.getId(), p.getNombre(),
                p.getCategoria() != null ? p.getCategoria().getNombre() : null,
                anterior, actual, actual - anterior, STOCK_MINIMO,
                origen, Instant.now());
    }
}
