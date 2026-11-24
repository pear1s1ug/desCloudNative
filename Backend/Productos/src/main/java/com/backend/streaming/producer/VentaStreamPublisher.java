package com.backend.streaming.producer;

import com.backend.streaming.event.VentaEvent;

/** Publica las ventas en el stream de analítica. OrdenService solo conoce esta interfaz. */
public interface VentaStreamPublisher {

    void ventaRegistrada(VentaEvent evento);
}
