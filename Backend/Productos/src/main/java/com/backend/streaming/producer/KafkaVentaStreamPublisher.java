package com.backend.streaming.producer;

import com.backend.streaming.config.StreamingProperties;
import com.backend.streaming.event.VentaEvent;
import org.springframework.stereotype.Component;

@Component
public class KafkaVentaStreamPublisher implements VentaStreamPublisher {

    private final KafkaEventSender sender;
    private final StreamingProperties props;

    public KafkaVentaStreamPublisher(KafkaEventSender sender, StreamingProperties props) {
        this.sender = sender;
        this.props = props;
    }

    /** Key = ordenId: todos los eventos de una orden caen en la misma partición (orden garantizado). */
    @Override
    public void ventaRegistrada(VentaEvent evento) {
        sender.enviar(props.topics().ventas(), String.valueOf(evento.ordenId()), evento, evento.tipo());
    }
}
