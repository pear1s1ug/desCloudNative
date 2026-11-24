package com.backend.analitica.model;

import com.backend.streaming.event.InventarioEvent;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Estado del inventario reconstruido desde el stream. */
public record ResumenInventario(
        int productos,
        int unidadesEnStock,
        int productosEnAlerta,
        long quiebres,
        List<EstadoProducto> enAlerta,
        List<Alerta> alertasRecientes,
        Map<InventarioEvent.TipoMovimiento, Long> movimientosPorTipo,
        Instant ultimaActualizacion) {

    public static final String NIVEL_OK = "OK";
    public static final String NIVEL_BAJO = "STOCK_BAJO";
    public static final String NIVEL_QUIEBRE = "QUIEBRE";

    public record EstadoProducto(Long productoId, String nombre, String categoria, int stock, int minimo,
                                 String nivel, String origen, Instant actualizado) {}

    public record Alerta(Long productoId, String nombre, String nivel, int stock, String origen, Instant fecha) {}
}
