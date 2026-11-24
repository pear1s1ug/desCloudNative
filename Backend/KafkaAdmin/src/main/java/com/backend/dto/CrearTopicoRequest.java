package com.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record CrearTopicoRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 200, message = "Máximo 200 caracteres")
        @Pattern(regexp = Validaciones.NOMBRE, message = Validaciones.MENSAJE_NOMBRE)
        String nombre,

        @Min(value = 1, message = "particiones debe ser >= 1")
        @Max(value = 50, message = "particiones debe ser <= 50")
        Integer particiones,

        @Min(value = 1, message = "replicas debe ser >= 1")
        @Max(value = 3, message = "replicas no puede superar la cantidad de brokers (3)")
        Short replicas,

        /** Configuraciones opcionales: retention.ms, cleanup.policy, min.insync.replicas... */
        Map<String, String> configuraciones) {
}
