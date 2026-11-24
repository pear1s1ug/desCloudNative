package com.backend.exception;

/** La operación choca con el estado de Kafka (tópico existente, protegido o grupo activo). Se responde 409. */
public class ConflictoException extends RuntimeException {

    public ConflictoException(String mensaje) {
        super(mensaje);
    }
}
