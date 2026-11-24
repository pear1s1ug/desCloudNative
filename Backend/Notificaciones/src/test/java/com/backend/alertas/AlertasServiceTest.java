package com.backend.alertas;

import com.backend.streaming.config.StreamingProperties;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.event.VentaEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AlertasServiceTest {

    private final AlertasService alertas = new AlertasService(new StreamingProperties(
            new StreamingProperties.Topics("v", "i"), "g", 1,
            new StreamingProperties.Reintentos(1000, 2, 3), 500000));

    @Test
    void ventaSobreElUmbral_generaAlerta() {
        assertThat(alertas.evaluarVenta(venta(650000))).isTrue();
        assertThat(alertas.evaluarVenta(venta(89990))).isFalse();
    }

    @Test
    void stockEnCero_solicitaReposicion_peroNoEnUnaBaja() {
        assertThat(alertas.evaluarInventario(mov(InventarioEvent.TipoMovimiento.VENTA, 0))).isTrue();
        assertThat(alertas.evaluarInventario(mov(InventarioEvent.TipoMovimiento.VENTA, 2))).isFalse();
        assertThat(alertas.evaluarInventario(mov(InventarioEvent.TipoMovimiento.BAJA, 0))).isFalse();
    }

    private static VentaEvent venta(double total) {
        return new VentaEvent("e", 1, "VENTA_REGISTRADA", 1L, "oid",
                List.of(new VentaEvent.Item(1L, "Monitor", "Monitores", 1, total, total)), 1, total, "WEB", Instant.now());
    }

    private static InventarioEvent mov(InventarioEvent.TipoMovimiento tipo, int stock) {
        return new InventarioEvent("e", 1, tipo, 7L, "Silla", "Sillas", 1, stock, stock - 1, 5, "ORDEN#1", Instant.now());
    }
}
