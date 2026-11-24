package com.backend.streaming.event;

import java.time.Instant;
import java.util.List;

/**
 * Evento del tópico nexus.ventas.eventos (key = ordenId).
 * Lleva todo lo necesario para calcular métricas de venta sin consultar la base de datos.
 */
public record VentaEvent(
        String eventoId,
        int version,
        String tipo,
        Long ordenId,
        String usuarioOid,
        List<Item> items,
        int unidades,
        Double total,
        String canal,
        Instant fecha) {

    public static final String TIPO = "VENTA_REGISTRADA";

    public record Item(
            Long productoId,
            String nombre,
            String categoria,
            Integer cantidad,
            Double precioUnitario,
            Double subtotal) {}
}
