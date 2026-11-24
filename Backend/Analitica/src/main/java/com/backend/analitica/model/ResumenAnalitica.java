package com.backend.analitica.model;

import java.time.Instant;

public record ResumenAnalitica(Instant generadoEn, ResumenVentas ventas, ResumenInventario inventario) {}
