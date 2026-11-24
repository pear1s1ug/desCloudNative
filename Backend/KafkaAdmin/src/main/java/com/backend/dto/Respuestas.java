package com.backend.dto;

import java.util.List;
import java.util.Map;

/** Respuestas de la API de administración. */
public final class Respuestas {

    private Respuestas() {}

    public record Broker(int id, String host, int puerto, boolean controlador) {}

    public record Cluster(String clusterId, int controladorId, List<Broker> brokers) {}

    public record TopicoResumen(String nombre, int particiones, int replicas, boolean interno, long mensajes) {}

    public record Particion(int particion, int lider, List<Integer> replicas, List<Integer> isr,
                            long offsetInicio, long offsetFin, long mensajes) {}

    public record Topico(String nombre, int particiones, int replicas, boolean interno,
                         List<Particion> detalle, Map<String, String> configuraciones,
                         boolean subReplicado) {}

    public record GrupoResumen(String groupId, String estado) {}

    public record Miembro(String consumerId, String clientId, String host, List<String> particiones) {}

    public record OffsetParticion(String topico, int particion, long offsetConfirmado, long offsetFinal, long lag) {}

    public record Grupo(String groupId, String estado, String asignador, Integer coordinador,
                        List<Miembro> miembros, List<OffsetParticion> offsets, long lagTotal) {}
}
