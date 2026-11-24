package com.backend.dto;

public final class Validaciones {

    /** Minúsculas, números y separadores '.', '-', '_' (sin el prefijo interno "__"). */
    public static final String NOMBRE = "^[a-z0-9]+([._-][a-zA-Z0-9]+)*$";
    /** Para consultas: permite además los tópicos internos (__consumer_offsets). */
    public static final String NOMBRE_O_INTERNO = "^(__)?[a-z0-9]+([._-][a-zA-Z0-9]+)*$";
    public static final String MENSAJE_NOMBRE =
            "Solo minúsculas y números, separados por '.', '-' o '_' (ej: nexus.pagos.eventos)";

    private Validaciones() {}
}
