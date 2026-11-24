package com.backend.api;

import com.backend.analitica.model.ResumenAnalitica;
import com.backend.analitica.model.ResumenInventario;
import com.backend.analitica.model.ResumenVentas;
import com.backend.analitica.service.InventarioAnaliticaService;
import com.backend.analitica.service.VentasAnaliticaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Indicadores en tiempo real (requiere JWT con rol Admin). */
@RestController
@RequestMapping("/api/analitica")
@Tag(name = "Analítica en tiempo real", description = "Indicadores calculados desde los tópicos Kafka")
public class AnaliticaController {

    private final VentasAnaliticaService ventas;
    private final InventarioAnaliticaService inventario;

    public AnaliticaController(VentasAnaliticaService ventas, InventarioAnaliticaService inventario) {
        this.ventas = ventas;
        this.inventario = inventario;
    }

    @Operation(summary = "Resumen completo: ventas e inventario")
    @GetMapping("/resumen")
    public ResumenAnalitica resumen() {
        return new ResumenAnalitica(Instant.now(), ventas.resumen(), inventario.resumen());
    }

    @Operation(summary = "Indicadores de venta")
    @GetMapping("/ventas")
    public ResumenVentas ventas() {
        return ventas.resumen();
    }

    @Operation(summary = "Estado del inventario y alertas")
    @GetMapping("/inventario")
    public ResumenInventario inventario() {
        return inventario.resumen();
    }
}
