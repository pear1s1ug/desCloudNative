package com.backend.analitica.service;

import com.backend.analitica.model.ResumenVentas;
import com.backend.streaming.event.VentaEvent;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lógica de dominio: indicadores de venta que se actualizan con cada evento del stream.
 * No conoce Kafka: recibe el evento ya validado desde el consumidor.
 */
@Service
public class VentasAnaliticaService {

    private static final int MINUTOS_SERIE = 10;
    private static final int ULTIMAS = 10;
    /** Simula que el almacén de métricas no responde (error transitorio) para probar reintentos y DLT. */
    static final String MARCA_FALLA = "#falla";

    private final Clock clock;

    private long ordenes;
    private long unidades;
    private double monto;
    private final Map<Long, ResumenVentas.ProductoVendido> porProducto = new HashMap<>();
    private final Map<String, ResumenVentas.Categoria> porCategoria = new HashMap<>();
    private final TreeMap<Instant, double[]> porMinuto = new TreeMap<>();
    private final Deque<ResumenVentas.VentaReciente> ultimas = new ArrayDeque<>();
    private final Map<Integer, Long> eventosPorParticion = new TreeMap<>();

    public VentasAnaliticaService() {
        this(Clock.systemUTC());
    }

    VentasAnaliticaService(Clock clock) {
        this.clock = clock;
    }

    public synchronized void registrarVenta(VentaEvent venta, int particion, long offset) {
        if (venta.items().stream().anyMatch(i -> i.nombre().contains(MARCA_FALLA))) {
            throw new IllegalStateException("Almacén de métricas no disponible (falla simulada)");
        }
        ordenes++;
        unidades += venta.unidades();
        monto += venta.total();

        for (VentaEvent.Item item : venta.items()) {
            porProducto.merge(item.productoId(),
                    new ResumenVentas.ProductoVendido(item.productoId(), item.nombre(), item.cantidad(), item.subtotal()),
                    (a, b) -> new ResumenVentas.ProductoVendido(a.productoId(), b.nombre(),
                            a.unidades() + b.unidades(), a.monto() + b.monto()));
            String cat = item.categoria() == null ? "Sin categoría" : item.categoria();
            porCategoria.merge(cat, new ResumenVentas.Categoria(cat, item.cantidad(), item.subtotal()),
                    (a, b) -> new ResumenVentas.Categoria(cat, a.unidades() + b.unidades(), a.monto() + b.monto()));
        }

        Instant minuto = venta.fecha().truncatedTo(ChronoUnit.MINUTES);
        porMinuto.computeIfAbsent(minuto, m -> new double[2]);
        porMinuto.get(minuto)[0] += 1;
        porMinuto.get(minuto)[1] += venta.total();
        porMinuto.headMap(Instant.now(clock).truncatedTo(ChronoUnit.MINUTES)
                .minus(MINUTOS_SERIE, ChronoUnit.MINUTES)).clear();

        ultimas.addFirst(new ResumenVentas.VentaReciente(venta.ordenId(), venta.unidades(), venta.total(),
                particion, offset, venta.fecha()));
        while (ultimas.size() > ULTIMAS) {
            ultimas.removeLast();
        }
        eventosPorParticion.merge(particion, 1L, Long::sum);
    }

    public synchronized ResumenVentas resumen() {
        Instant ahora = Instant.now(clock);
        Instant haceUnMinuto = ahora.minus(1, ChronoUnit.MINUTES);
        long ordenesUltimoMinuto = ultimas.stream().filter(v -> v.fecha().isAfter(haceUnMinuto)).count();

        List<ResumenVentas.PuntoSerie> serie = new ArrayList<>();
        Instant inicio = ahora.truncatedTo(ChronoUnit.MINUTES).minus(MINUTOS_SERIE - 1, ChronoUnit.MINUTES);
        for (int i = 0; i < MINUTOS_SERIE; i++) {
            Instant m = inicio.plus(i, ChronoUnit.MINUTES);
            double[] v = porMinuto.getOrDefault(m, new double[2]);
            serie.add(new ResumenVentas.PuntoSerie(m, (long) v[0], v[1]));
        }

        List<ResumenVentas.ProductoVendido> top = porProducto.values().stream()
                .sorted(Comparator.comparingDouble(ResumenVentas.ProductoVendido::monto).reversed())
                .limit(5).toList();
        List<ResumenVentas.Categoria> categorias = porCategoria.values().stream()
                .sorted(Comparator.comparingDouble(ResumenVentas.Categoria::monto).reversed()).toList();

        return new ResumenVentas(ordenes, unidades, redondear(monto),
                ordenes == 0 ? 0 : redondear(monto / ordenes), ordenesUltimoMinuto,
                serie, top, categorias, List.copyOf(ultimas), new LinkedHashMap<>(eventosPorParticion));
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
