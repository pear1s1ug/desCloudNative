package com.backend.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.Map;

public record ActualizarConfigRequest(
        @NotEmpty(message = "Indica al menos una configuración") Map<String, String> configuraciones) {
}
