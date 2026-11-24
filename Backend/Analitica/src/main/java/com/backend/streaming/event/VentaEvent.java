package com.backend.streaming.event;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;
import java.util.List;

/**
 * Venta registrada (tópico nexus.ventas.eventos, key = ordenId). Mismo contrato que el productor
 * (infra/eventos.md). Las anotaciones validan el payload antes de procesarlo.
 */
public record VentaEvent(
        @NotBlank String eventoId,
        int version,
        @NotBlank String tipo,
        @NotNull Long ordenId,
        String usuarioOid,
        @NotEmpty List<@Valid Item> items,
        @Positive int unidades,
        @NotNull @Positive Double total,
        String canal,
        @NotNull Instant fecha) {

    public record Item(
            @NotNull Long productoId,
            @NotBlank String nombre,
            String categoria,
            @NotNull @Positive Integer cantidad,
            @NotNull @PositiveOrZero Double precioUnitario,
            @NotNull @PositiveOrZero Double subtotal) {}
}
