package com.backend.streaming.soporte;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** Valida el payload con Bean Validation; si falla lanza EventoInvalidoException con el detalle. */
@Component
public class ValidadorEventos {

    private final Validator validator;

    public ValidadorEventos(Validator validator) {
        this.validator = validator;
    }

    public <T> T validar(T evento) {
        if (evento == null) {
            throw new EventoInvalidoException("Mensaje sin cuerpo (value nulo)");
        }
        Set<ConstraintViolation<T>> errores = validator.validate(evento);
        if (!errores.isEmpty()) {
            String detalle = errores.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", "));
            throw new EventoInvalidoException("Evento inválido: " + detalle);
        }
        return evento;
    }
}
