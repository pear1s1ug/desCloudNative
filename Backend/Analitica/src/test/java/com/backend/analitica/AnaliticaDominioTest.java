package com.backend.analitica;

import com.backend.analitica.model.ResumenInventario;
import com.backend.analitica.model.ResumenVentas;
import com.backend.analitica.service.InventarioAnaliticaService;
import com.backend.analitica.service.VentasAnaliticaService;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.event.VentaEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reglas de dominio de la analítica, sin Kafka. */
class AnaliticaDominioTest {

    @Test
    void ventas_acumulaIndicadores_yTopProductos() {
        VentasAnaliticaService svc = new VentasAnaliticaService();
        svc.registrarVenta(venta(1L, "Teclado", "Periféricos", 2, 50.0), 0, 10);
        svc.registrarVenta(venta(2L, "Monitor", "Monitores", 1, 200.0), 1, 4);
        svc.registrarVenta(venta(3L, "Teclado", "Periféricos", 1, 50.0), 0, 11);

        ResumenVentas r = svc.resumen();
        assertThat(r.ordenes()).isEqualTo(3);
        assertThat(r.unidades()).isEqualTo(4);
        assertThat(r.montoTotal()).isEqualTo(350.0);
        assertThat(r.ticketPromedio()).isEqualTo(116.67);
        assertThat(r.topProductos().get(0).nombre()).isEqualTo("Monitor");
        assertThat(r.porCategoria()).hasSize(2);
        assertThat(r.eventosPorParticion()).containsEntry(0, 2L).containsEntry(1, 1L);
        assertThat(r.ultimas().get(0).ordenId()).isEqualTo(3L);
    }

    @Test
    void ventas_fallaSimulada_lanzaErrorTransitorio() {
        VentasAnaliticaService svc = new VentasAnaliticaService();
        assertThatThrownBy(() -> svc.registrarVenta(venta(9L, "Mouse #falla", "Periféricos", 1, 10.0), 0, 1))
                .isInstanceOf(IllegalStateException.class);
        assertThat(svc.resumen().ordenes()).isZero();
    }

    @Test
    void inventario_abreYCierraAlertas_segunElNivelDeStock() {
        InventarioAnaliticaService svc = new InventarioAnaliticaService();
        svc.aplicarMovimiento(mov(InventarioEvent.TipoMovimiento.ALTA, 7L, 10));
        assertThat(svc.resumen().productosEnAlerta()).isZero();

        svc.aplicarMovimiento(mov(InventarioEvent.TipoMovimiento.VENTA, 7L, 3));
        ResumenInventario r = svc.resumen();
        assertThat(r.productosEnAlerta()).isEqualTo(1);
        assertThat(r.enAlerta().get(0).nivel()).isEqualTo(ResumenInventario.NIVEL_BAJO);

        svc.aplicarMovimiento(mov(InventarioEvent.TipoMovimiento.VENTA, 7L, 0));
        assertThat(svc.resumen().quiebres()).isEqualTo(1);
        assertThat(svc.resumen().alertasRecientes()).hasSize(2);

        svc.aplicarMovimiento(mov(InventarioEvent.TipoMovimiento.AJUSTE, 7L, 20));
        assertThat(svc.resumen().productosEnAlerta()).isZero();
        assertThat(svc.resumen().movimientosPorTipo()).containsEntry(InventarioEvent.TipoMovimiento.VENTA, 2L);
    }

    @Test
    void inventario_bajaQuitaElProducto() {
        InventarioAnaliticaService svc = new InventarioAnaliticaService();
        svc.aplicarMovimiento(mov(InventarioEvent.TipoMovimiento.ALTA, 8L, 2));
        svc.aplicarMovimiento(mov(InventarioEvent.TipoMovimiento.BAJA, 8L, 0));
        assertThat(svc.resumen().productos()).isZero();
    }

    static VentaEvent venta(Long ordenId, String producto, String categoria, int cantidad, double precio) {
        return new VentaEvent(UUID.randomUUID().toString(), 1, "VENTA_REGISTRADA", ordenId, "oid",
                List.of(new VentaEvent.Item(ordenId * 100, producto, categoria, cantidad, precio, precio * cantidad)),
                cantidad, precio * cantidad, "WEB", Instant.now());
    }

    static InventarioEvent mov(InventarioEvent.TipoMovimiento tipo, Long id, int stock) {
        return new InventarioEvent(UUID.randomUUID().toString(), 1, tipo, id, "Producto " + id, "Periféricos",
                null, stock, null, 5, "TEST", Instant.now());
    }
}
