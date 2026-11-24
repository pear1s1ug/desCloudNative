package com.backend.exception;

/** El clúster no respondió a tiempo. Se responde 503. */
public class KafkaNoDisponibleException extends RuntimeException {

    public KafkaNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
