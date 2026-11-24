package com.backend.streaming.producer;

import com.backend.streaming.config.StreamingProperties;
import com.backend.streaming.event.InventarioEvent;
import org.springframework.stereotype.Component;

@Component
public class KafkaInventarioStreamPublisher implements InventarioStreamPublisher {

    private final KafkaEventSender sender;
    private final StreamingProperties props;

    public KafkaInventarioStreamPublisher(KafkaEventSender sender, StreamingProperties props) {
        this.sender = sender;
        this.props = props;
    }

    /**
     * Key = productoId: los movimientos de un producto quedan ordenados en una partición
     * y la compactación conserva el último stock de cada producto.
     */
    @Override
    public void movimiento(InventarioEvent evento) {
        sender.enviar(props.topics().inventario(), String.valueOf(evento.productoId()), evento,
                "INVENTARIO_" + evento.tipo().name());
    }
}
