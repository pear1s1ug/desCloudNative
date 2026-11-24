package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;

/**
 * Reposiciona los offsets de un grupo sobre un tópico (reprocesar o saltar mensajes).
 * EARLIEST: desde el inicio retenido · LATEST: solo lo nuevo · OFFSET: offset fijo en todas las particiones ·
 * FECHA: primer offset desde esa fecha.
 */
public record ResetOffsetsRequest(
        @NotBlank String topico,
        @NotNull Estrategia estrategia,
        @PositiveOrZero Long offset,
        Instant fecha) {

    public enum Estrategia { EARLIEST, LATEST, OFFSET, FECHA }
}
