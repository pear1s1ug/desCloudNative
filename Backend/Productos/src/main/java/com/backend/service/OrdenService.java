package com.backend.service;

import com.backend.dto.OrdenRequest;
import com.backend.dto.OrdenResponse;
import com.backend.messaging.event.OrdenCreadaEvent;
import com.backend.messaging.producer.OrdenEventPublisher;
import com.backend.model.DetalleOrdenModel;
import com.backend.model.OrdenModel;
import com.backend.model.ProductoModel;
import com.backend.repository.OrdenRepository;
import com.backend.repository.ProductoRepository;
import com.backend.streaming.event.InventarioEvent;
import com.backend.streaming.event.VentaEvent;
import com.backend.streaming.producer.InventarioStreamPublisher;
import com.backend.streaming.producer.VentaStreamPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OrdenService {

    private final OrdenRepository ordenRepository;
    private final ProductoRepository productoRepository;
    private final OrdenEventPublisher eventPublisher;          // RabbitMQ: ticket de compra (tarea)
    private final VentaStreamPublisher ventaStream;            // Kafka: stream de ventas (analítica)
    private final InventarioStreamPublisher inventarioStream;  // Kafka: stream de inventario

    public OrdenService(OrdenRepository ordenRepository,
                        ProductoRepository productoRepository,
                        OrdenEventPublisher eventPublisher,
                        VentaStreamPublisher ventaStream,
                        InventarioStreamPublisher inventarioStream) {
        this.ordenRepository = ordenRepository;
        this.productoRepository = productoRepository;
        this.eventPublisher = eventPublisher;
        this.ventaStream = ventaStream;
        this.inventarioStream = inventarioStream;
    }

    @Transactional
    public OrdenResponse crear(String usuarioOid, OrdenRequest request) {
        Long usuarioId = ordenRepository.buscarUsuarioIdPorOid(usuarioOid)
                .orElseThrow(() -> new IllegalArgumentException("El usuario no tiene un perfil registrado"));

        OrdenModel orden = OrdenModel.builder()
                .usuarioId(usuarioId)
                .fecha(LocalDateTime.now())
                .total(0.0)
                .build();

        List<OrdenCreadaEvent.Item> items = new ArrayList<>();
        List<VentaEvent.Item> itemsVenta = new ArrayList<>();
        List<InventarioEvent> movimientos = new ArrayList<>();
        double total = 0;
        int unidades = 0;

        for (OrdenRequest.Item item : request.getItems()) {
            ProductoModel producto = productoRepository.findById(item.getProductoId())
                    .orElseThrow(() -> new IllegalArgumentException("El producto " + item.getProductoId() + " no existe"));

            if (producto.getStock() < item.getCantidad()) {
                throw new IllegalArgumentException("Stock insuficiente para '" + producto.getNombre() + "'");
            }
            int stockAnterior = producto.getStock();
            producto.setStock(stockAnterior - item.getCantidad());

            orden.getDetalles().add(DetalleOrdenModel.builder()
                    .productoId(producto.getId())
                    .cantidad(item.getCantidad())
                    .precioUnitario(producto.getPrecio())
                    .build());

            double subtotal = producto.getPrecio() * item.getCantidad();
            items.add(new OrdenCreadaEvent.Item(
                    producto.getId(), producto.getNombre(), item.getCantidad(), producto.getPrecio()));
            itemsVenta.add(new VentaEvent.Item(
                    producto.getId(), producto.getNombre(), producto.getCategoria().getNombre(),
                    item.getCantidad(), producto.getPrecio(), subtotal));
            movimientos.add(InventarioEventos.movimiento(InventarioEvent.TipoMovimiento.VENTA,
                    producto, stockAnterior, null));
            total += subtotal;
            unidades += item.getCantidad();
        }

        orden.setTotal(total);
        OrdenModel guardada = ordenRepository.save(orden);
        Instant ahora = Instant.now();

        // RabbitMQ (Ev 2): tarea puntual, un consumidor genera el ticket
        eventPublisher.ordenCreada(new OrdenCreadaEvent(guardada.getId(), usuarioOid, items, total, ahora));

        // Kafka (Ev 3): hechos de negocio para análisis en tiempo real; se envían tras el commit
        ventaStream.ventaRegistrada(new VentaEvent(
                UUID.randomUUID().toString(), 1, VentaEvent.TIPO, guardada.getId(), usuarioOid,
                itemsVenta, unidades, total, "WEB", ahora));
        movimientos.forEach(m -> inventarioStream.movimiento(m.conOrigen("ORDEN#" + guardada.getId())));

        return new OrdenResponse(guardada.getId(), total, items.size());
    }
}
