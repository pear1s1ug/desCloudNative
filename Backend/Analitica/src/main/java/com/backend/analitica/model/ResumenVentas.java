package com.backend.analitica.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Indicadores de venta calculados desde el stream. */
public record ResumenVentas(
        long ordenes,
        long unidades,
        double montoTotal,
        double ticketPromedio,
        long ordenesUltimoMinuto,
        List<PuntoSerie> porMinuto,
        List<ProductoVendido> topProductos,
        List<Categoria> porCategoria,
        List<VentaReciente> ultimas,
        Map<Integer, Long> eventosPorParticion) {

    public record PuntoSerie(Instant minuto, long ordenes, double monto) {}

    public record ProductoVendido(Long productoId, String nombre, long unidades, double monto) {}

    public record Categoria(String categoria, long unidades, double monto) {}

    public record VentaReciente(Long ordenId, int unidades, double total, int particion, long offset, Instant fecha) {}
}
