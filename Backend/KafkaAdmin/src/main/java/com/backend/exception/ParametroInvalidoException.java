package com.backend.exception;

/** Parámetro de configuración no permitido o con un valor inválido. Se responde 400. */
public class ParametroInvalidoException extends RuntimeException {

    public ParametroInvalidoException(String mensaje) {
        super(mensaje);
    }
}
