package com.backend.streaming.soporte;

/**
 * Error NO recuperable: el evento no cumple el contrato. Reintentarlo no sirve,
 * por eso el DefaultErrorHandler lo envía directo al DLT.
 */
public class EventoInvalidoException extends RuntimeException {
    public EventoInvalidoException(String message) {
        super(message);
    }
}
