package com.backend.streaming;

import com.backend.streaming.event.VentaEvent;
import com.backend.streaming.soporte.EventoInvalidoException;
import com.backend.streaming.soporte.ValidadorEventos;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidadorEventosTest {

    private final ValidadorEventos validador =
            new ValidadorEventos(Validation.buildDefaultValidatorFactory().getValidator());

    @Test
    void ventaSinItems_esInvalida() {
        VentaEvent sinItems = new VentaEvent("e-1", 1, "VENTA_REGISTRADA", 1L, "oid", List.of(), 0, 0.0, "WEB", Instant.now());
        assertThatThrownBy(() -> validador.validar(sinItems))
                .isInstanceOf(EventoInvalidoException.class)
                .hasMessageContaining("items")
                .hasMessageContaining("total");
    }

    @Test
    void valueNulo_esInvalido() {
        assertThatThrownBy(() -> validador.validar(null)).isInstanceOf(EventoInvalidoException.class);
    }
}
