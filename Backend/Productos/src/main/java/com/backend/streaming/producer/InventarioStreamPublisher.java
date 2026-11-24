package com.backend.streaming.producer;

import com.backend.streaming.event.InventarioEvent;

/** Publica los cambios de stock. ProductoService y OrdenService solo conocen esta interfaz. */
public interface InventarioStreamPublisher {

    void movimiento(InventarioEvent evento);
}
