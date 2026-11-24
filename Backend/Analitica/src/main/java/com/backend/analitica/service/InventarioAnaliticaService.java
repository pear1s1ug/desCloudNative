package com.backend.analitica.service;

import com.backend.analitica.model.ResumenInventario;
import com.backend.streaming.event.InventarioEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lógica de dominio: estado vigente del stock por producto y alertas que se abren o se cierran
 * automáticamente según llegan los movimientos.
 */
@Service
public class InventarioAnaliticaService {

    private static final Logger log = LoggerFactory.getLogger(InventarioAnaliticaService.class);
    private static final int MAX_ALERTAS = 20;

    private final Map<Long, ResumenInventario.EstadoProducto> estado = new HashMap<>();
    private final Map<InventarioEvent.TipoMovimiento, Long> movimientos = new EnumMap<>(InventarioEvent.TipoMovimiento.class);
    private final Deque<ResumenInventario.Alerta> historialAlertas = new ArrayDeque<>();
    private Instant ultimaActualizacion;

    public synchronized void aplicarMovimiento(InventarioEvent mov) {
        if (mov.nombre().contains(VentasAnaliticaService.MARCA_FALLA)) {
            throw new IllegalStateException("Almacén de métricas no disponible (falla simulada)");
        }
        movimientos.merge(mov.tipo(), 1L, Long::sum);
        ultimaActualizacion = mov.fecha();

        if (mov.tipo() == InventarioEvent.TipoMovimiento.BAJA) {
            estado.remove(mov.productoId());
            return;
        }

        ResumenInventario.EstadoProducto anterior = estado.get(mov.productoId());
        String nivelAnterior = anterior == null ? ResumenInventario.NIVEL_OK : anterior.nivel();
        ResumenInventario.EstadoProducto nuevo = new ResumenInventario.EstadoProducto(
                mov.productoId(), mov.nombre(), mov.categoria(), mov.stockActual(), mov.stockMinimo(),
                nivel(mov.stockActual(), mov.stockMinimo()), mov.origen(), mov.fecha());
        estado.put(mov.productoId(), nuevo);

        // Proceso derivado del stream: se abre una alerta cuando el producto cambia de nivel
        if (!nuevo.nivel().equals(nivelAnterior) && !ResumenInventario.NIVEL_OK.equals(nuevo.nivel())) {
            ResumenInventario.Alerta alerta = new ResumenInventario.Alerta(nuevo.productoId(), nuevo.nombre(),
                    nuevo.nivel(), nuevo.stock(), nuevo.origen(), mov.fecha());
            historialAlertas.addFirst(alerta);
            while (historialAlertas.size() > MAX_ALERTAS) {
                historialAlertas.removeLast();
            }
            log.warn("[ALERTA {}] {} (id {}) quedó con {} unidad(es); origen {}",
                    alerta.nivel(), alerta.nombre(), alerta.productoId(), alerta.stock(), alerta.origen());
        } else if (ResumenInventario.NIVEL_OK.equals(nuevo.nivel()) && !ResumenInventario.NIVEL_OK.equals(nivelAnterior)) {
            log.info("[ALERTA RESUELTA] {} (id {}) repuesto a {} unidad(es)", nuevo.nombre(), nuevo.productoId(), nuevo.stock());
        }
    }

    public synchronized ResumenInventario resumen() {
        List<ResumenInventario.EstadoProducto> enAlerta = estado.values().stream()
                .filter(p -> !ResumenInventario.NIVEL_OK.equals(p.nivel()))
                .sorted(Comparator.comparingInt(ResumenInventario.EstadoProducto::stock))
                .toList();
        long quiebres = enAlerta.stream().filter(p -> ResumenInventario.NIVEL_QUIEBRE.equals(p.nivel())).count();
        int unidades = estado.values().stream().mapToInt(ResumenInventario.EstadoProducto::stock).sum();
        return new ResumenInventario(estado.size(), unidades, enAlerta.size(), quiebres, enAlerta,
                List.copyOf(historialAlertas), new EnumMap<>(movimientos), ultimaActualizacion);
    }

    static String nivel(int stock, int minimo) {
        if (stock == 0) {
            return ResumenInventario.NIVEL_QUIEBRE;
        }
        return stock < minimo ? ResumenInventario.NIVEL_BAJO : ResumenInventario.NIVEL_OK;
    }
}
