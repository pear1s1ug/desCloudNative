package com.backend.alertas;

import com.backend.streaming.config.StreamingProperties;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.event.VentaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Lógica de dominio de las alertas derivadas del streaming (sin dependencias de Kafka).
 *  - Venta de alto monto: aviso al área comercial para validar la compra.
 *  - Quiebre de stock: solicitud de reposición al área de compras.
 * El envío real (correo, Slack) se simula con el log, igual que en la Ev 2.
 */
@Service
public class AlertasService {

    private static final Logger log = LoggerFactory.getLogger(AlertasService.class);

    private final double umbralAltoMonto;

    public AlertasService(StreamingProperties props) {
        this.umbralAltoMonto = props.umbralAltoMonto();
    }

    /** @return true si se generó una alerta. */
    public boolean evaluarVenta(VentaEvent venta) {
        if (venta.total() < umbralAltoMonto) {
            return false;
        }
        log.warn("[ALERTA VENTA ALTO MONTO] Orden #{} por ${} ({} unidades) supera el umbral de ${}: "
                        + "aviso enviado al área comercial",
                venta.ordenId(), venta.total(), venta.unidades(), umbralAltoMonto);
        return true;
    }

    /** @return true si se solicitó reposición. */
    public boolean evaluarInventario(InventarioEvent mov) {
        boolean quiebre = mov.stockActual() == 0 && mov.tipo() != InventarioEvent.TipoMovimiento.BAJA;
        if (!quiebre) {
            return false;
        }
        int sugerido = Math.max(mov.stockMinimo() * 2, 10);
        log.warn("[REPOSICIÓN] {} (id {}) sin stock tras {} ({}): se solicitan {} unidades a compras",
                mov.nombre(), mov.productoId(), mov.tipo(), mov.origen(), sugerido);
        return true;
    }
}
