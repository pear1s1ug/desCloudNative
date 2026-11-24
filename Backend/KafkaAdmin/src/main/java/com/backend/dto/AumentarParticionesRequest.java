package com.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AumentarParticionesRequest(
        @NotNull @Min(value = 2, message = "total debe ser >= 2") @Max(value = 50, message = "total debe ser <= 50")
        Integer total) {
}
