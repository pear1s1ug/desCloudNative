package com.backend.streaming.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;

/** Cambio de stock (tópico nexus.inventario.eventos, key = productoId). */
public record InventarioEvent(
        @NotBlank String eventoId,
        int version,
        @NotNull TipoMovimiento tipo,
        @NotNull Long productoId,
        @NotBlank String nombre,
        String categoria,
        Integer stockAnterior,
        @NotNull @PositiveOrZero Integer stockActual,
        Integer variacion,
        @NotNull @PositiveOrZero Integer stockMinimo,
        String origen,
        @NotNull Instant fecha) {

    public enum TipoMovimiento { ALTA, AJUSTE, VENTA, BAJA }
}
