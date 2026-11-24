package com.backend.service;

import com.backend.config.TopicosProperties;
import com.backend.dto.CrearTopicoRequest;
import com.backend.dto.ResetOffsetsRequest;
import com.backend.dto.Respuestas;
import com.backend.exception.ConflictoException;
import com.backend.exception.KafkaNoDisponibleException;
import com.backend.exception.ParametroInvalidoException;
import com.backend.exception.RecursoNoEncontradoException;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AlterConfigOp;
import org.apache.kafka.clients.admin.Config;
import org.apache.kafka.clients.admin.ConfigEntry;
import org.apache.kafka.clients.admin.ConsumerGroupDescription;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.apache.kafka.clients.admin.GroupListing;
import org.apache.kafka.clients.admin.ListGroupsOptions;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.ListTopicsOptions;
import org.apache.kafka.clients.admin.NewPartitions;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.errors.GroupIdNotFoundException;
import org.apache.kafka.common.errors.GroupNotEmptyException;
import org.apache.kafka.common.errors.InvalidConfigurationException;
import org.apache.kafka.common.errors.InvalidPartitionsException;
import org.apache.kafka.common.errors.InvalidReplicationFactorException;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.apache.kafka.common.KafkaFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Única clase que usa el AdminClient de Kafka. El controlador solo valida la entrada y delega aquí.
 * Reglas:
 *  - Los tópicos del sistema (app.kafka.topicos) y los internos (__*) no se pueden borrar desde la API.
 *  - Solo se aceptan configuraciones de una lista conocida y con valores válidos.
 *  - Los offsets de un grupo solo se reposicionan si el grupo no tiene consumidores activos.
 */
@Service
public class KafkaAdminService {

    private static final Logger log = LoggerFactory.getLogger(KafkaAdminService.class);
    private static final long TIMEOUT_SEG = 15;

    /** Configuraciones de tópico que la API permite cambiar. */
    static final Set<String> CONFIGS_PERMITIDAS = Set.of(
            "retention.ms", "retention.bytes", "cleanup.policy", "min.insync.replicas",
            "segment.ms", "segment.bytes", "max.message.bytes", "compression.type",
            "delete.retention.ms", "min.compaction.lag.ms", "max.compaction.lag.ms",
            "min.cleanable.dirty.ratio", "message.timestamp.type", "unclean.leader.election.enable");
    private static final Set<String> CLEANUP = Set.of("delete", "compact", "compact,delete", "delete,compact");
    private static final Set<String> COMPRESION = Set.of("producer", "uncompressed", "gzip", "snappy", "lz4", "zstd");

    private final AdminClient admin;
    private final Set<String> protegidos;

    public KafkaAdminService(AdminClient admin, TopicosProperties props) {
        this.admin = admin;
        this.protegidos = props.topicos().stream().map(TopicosProperties.Topico::nombre).collect(Collectors.toSet());
    }

    // ===================== Clúster =====================

    public Respuestas.Cluster cluster() {
        DescribeClusterResult r = admin.describeCluster();
        Node controlador = esperar(r.controller(), "describir el clúster");
        List<Respuestas.Broker> brokers = esperar(r.nodes(), "describir el clúster").stream()
                .sorted(Comparator.comparingInt(Node::id))
                .map(n -> new Respuestas.Broker(n.id(), n.host(), n.port(), n.id() == controlador.id()))
                .toList();
        return new Respuestas.Cluster(esperar(r.clusterId(), "describir el clúster"), controlador.id(), brokers);
    }

    // ===================== Tópicos =====================

    public List<Respuestas.TopicoResumen> listarTopicos(boolean incluirInternos) {
        var listings = esperar(admin.listTopics(new ListTopicsOptions().listInternal(incluirInternos)).listings(),
                "listar tópicos");
        List<String> nombres = listings.stream().map(l -> l.name()).sorted().toList();
        if (nombres.isEmpty()) {
            return List.of();
        }
        Map<String, TopicDescription> desc = esperar(admin.describeTopics(nombres).allTopicNames(), "describir tópicos");
        Map<TopicPartition, Long> mensajes = mensajesPorParticion(desc.values());
        return nombres.stream().map(n -> {
            TopicDescription d = desc.get(n);
            long total = d.partitions().stream()
                    .mapToLong(p -> mensajes.getOrDefault(new TopicPartition(n, p.partition()), 0L)).sum();
            return new Respuestas.TopicoResumen(n, d.partitions().size(),
                    d.partitions().get(0).replicas().size(), d.isInternal(), total);
        }).toList();
    }

    public Respuestas.Topico obtenerTopico(String nombre) {
        TopicDescription d = describir(nombre);
        Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> inicio = offsets(d, OffsetSpec.earliest());
        Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> fin = offsets(d, OffsetSpec.latest());

        List<Respuestas.Particion> particiones = d.partitions().stream().map(p -> {
            TopicPartition tp = new TopicPartition(nombre, p.partition());
            long ini = inicio.get(tp).offset();
            long f = fin.get(tp).offset();
            return new Respuestas.Particion(p.partition(), p.leader() == null ? -1 : p.leader().id(),
                    p.replicas().stream().map(Node::id).toList(), p.isr().stream().map(Node::id).toList(),
                    ini, f, f - ini);
        }).toList();
        boolean subReplicado = d.partitions().stream().anyMatch(p -> p.isr().size() < p.replicas().size());

        return new Respuestas.Topico(nombre, particiones.size(),
                d.partitions().get(0).replicas().size(), d.isInternal(), particiones,
                configuracionesNoPorDefecto(nombre), subReplicado);
    }

    public Respuestas.Topico crearTopico(CrearTopicoRequest req) {
        if (req.nombre().startsWith("__")) {
            throw new ConflictoException("Los nombres que empiezan con '__' están reservados por Kafka");
        }
        int particiones = req.particiones() == null ? 3 : req.particiones();
        short replicas = req.replicas() == null ? 3 : req.replicas();
        Map<String, String> configs = req.configuraciones() == null ? Map.of() : req.configuraciones();
        validarConfiguraciones(configs, replicas);

        NewTopic topico = new NewTopic(req.nombre(), particiones, replicas).configs(configs);
        try {
            admin.createTopics(List.of(topico)).all().get(TIMEOUT_SEG, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof TopicExistsException) {
                throw new ConflictoException("El tópico '" + req.nombre() + "' ya existe");
            }
            if (e.getCause() instanceof InvalidReplicationFactorException
                    || e.getCause() instanceof InvalidConfigurationException) {
                throw new ParametroInvalidoException(e.getCause().getMessage());
            }
            throw noDisponible("crear el tópico", e);
        } catch (InterruptedException | TimeoutException e) {
            throw noDisponible("crear el tópico", e);
        }
        log.info("Tópico creado: {} (particiones={}, réplicas={}, configs={})", req.nombre(), particiones, replicas, configs);
        return obtenerTopico(req.nombre());
    }

    /** SET de configuraciones (las no indicadas quedan igual). */
    public Respuestas.Topico actualizarConfiguraciones(String nombre, Map<String, String> configs) {
        TopicDescription d = describir(nombre);
        validarConfiguraciones(configs, d.partitions().get(0).replicas().size());
        List<AlterConfigOp> ops = configs.entrySet().stream()
                .map(e -> new AlterConfigOp(new ConfigEntry(e.getKey(), e.getValue()), AlterConfigOp.OpType.SET))
                .toList();
        alterar(nombre, ops);
        log.info("Configuración de {} actualizada: {}", nombre, configs);
        return obtenerTopico(nombre);
    }

    /** DELETE de una configuración: el tópico vuelve al valor por defecto del broker. */
    public Respuestas.Topico restablecerConfiguracion(String nombre, String clave) {
        describir(nombre);
        if (!CONFIGS_PERMITIDAS.contains(clave)) {
            throw new ParametroInvalidoException("Configuración no administrable: " + clave);
        }
        alterar(nombre, List.of(new AlterConfigOp(new ConfigEntry(clave, null), AlterConfigOp.OpType.DELETE)));
        log.info("Configuración {} de {} restablecida al valor por defecto", clave, nombre);
        return obtenerTopico(nombre);
    }

    /** Kafka solo permite aumentar particiones (reducirlas rompería el orden por key). */
    public Respuestas.Topico aumentarParticiones(String nombre, int total) {
        TopicDescription d = describir(nombre);
        if (total <= d.partitions().size()) {
            throw new ParametroInvalidoException("El tópico ya tiene " + d.partitions().size()
                    + " particiones; solo se puede aumentar");
        }
        try {
            admin.createPartitions(Map.of(nombre, NewPartitions.increaseTo(total))).all().get(TIMEOUT_SEG, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof InvalidPartitionsException) {
                throw new ParametroInvalidoException(e.getCause().getMessage());
            }
            throw noDisponible("aumentar particiones", e);
        } catch (InterruptedException | TimeoutException e) {
            throw noDisponible("aumentar particiones", e);
        }
        log.info("Particiones de {} aumentadas de {} a {}", nombre, d.partitions().size(), total);
        return obtenerTopico(nombre);
    }

    public void eliminarTopico(String nombre) {
        if (protegidos.contains(nombre) || nombre.startsWith("__")) {
            throw new ConflictoException("'" + nombre + "' es un tópico del sistema y no se puede eliminar desde la API");
        }
        describir(nombre);
        esperar(admin.deleteTopics(List.of(nombre)).all(), "eliminar el tópico");
        log.info("Tópico eliminado: {}", nombre);
    }

    // ===================== Consumer groups =====================

    public List<Respuestas.GrupoResumen> listarGrupos() {
        Collection<GroupListing> grupos = esperar(admin.listGroups(ListGroupsOptions.forConsumerGroups()).all(),
                "listar consumer groups");
        return grupos.stream()
                .map(g -> new Respuestas.GrupoResumen(g.groupId(),
                        g.groupState().map(Enum::name).orElse("UNKNOWN")))
                .sorted(Comparator.comparing(Respuestas.GrupoResumen::groupId))
                .toList();
    }

    public Respuestas.Grupo obtenerGrupo(String groupId) {
        ConsumerGroupDescription d = describirGrupo(groupId);
        Map<TopicPartition, OffsetAndMetadata> confirmados =
                esperar(admin.listConsumerGroupOffsets(groupId).partitionsToOffsetAndMetadata(), "leer offsets del grupo");

        Map<TopicPartition, OffsetSpec> pedir = new HashMap<>();
        confirmados.keySet().forEach(tp -> pedir.put(tp, OffsetSpec.latest()));
        Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> finales = pedir.isEmpty()
                ? Map.of() : esperar(admin.listOffsets(pedir).all(), "leer offsets finales");

        List<Respuestas.OffsetParticion> offsets = confirmados.entrySet().stream()
                .filter(e -> e.getValue() != null)
                .sorted(Comparator.comparing((Map.Entry<TopicPartition, OffsetAndMetadata> e) -> e.getKey().topic())
                        .thenComparingInt(e -> e.getKey().partition()))
                .map(e -> {
                    long fin = finales.get(e.getKey()).offset();
                    long conf = e.getValue().offset();
                    return new Respuestas.OffsetParticion(e.getKey().topic(), e.getKey().partition(), conf, fin,
                            Math.max(0, fin - conf));
                }).toList();

        List<Respuestas.Miembro> miembros = d.members().stream()
                .map(m -> new Respuestas.Miembro(m.consumerId(), m.clientId(), m.host(),
                        m.assignment().topicPartitions().stream()
                                .map(tp -> tp.topic() + "-" + tp.partition()).sorted().toList()))
                .sorted(Comparator.comparing(Respuestas.Miembro::clientId))
                .toList();

        long lagTotal = offsets.stream().mapToLong(Respuestas.OffsetParticion::lag).sum();
        return new Respuestas.Grupo(groupId, d.groupState().name(), d.partitionAssignor(),
                d.coordinator() == null ? null : d.coordinator().id(), miembros, offsets, lagTotal);
    }

    public Respuestas.Grupo reposicionarOffsets(String groupId, ResetOffsetsRequest req) {
        ConsumerGroupDescription d = describirGrupo(groupId);
        if (!d.members().isEmpty()) {
            throw new ConflictoException("El grupo '" + groupId + "' tiene " + d.members().size()
                    + " consumidor(es) activo(s); detenlos antes de reposicionar los offsets");
        }
        TopicDescription topico = describir(req.topico());
        OffsetSpec spec = switch (req.estrategia()) {
            case EARLIEST -> OffsetSpec.earliest();
            case LATEST -> OffsetSpec.latest();
            case FECHA -> {
                if (req.fecha() == null) {
                    throw new ParametroInvalidoException("La estrategia FECHA requiere 'fecha'");
                }
                yield OffsetSpec.forTimestamp(req.fecha().toEpochMilli());
            }
            case OFFSET -> null;
        };
        Map<TopicPartition, OffsetAndMetadata> nuevos = new LinkedHashMap<>();
        if (spec == null) {
            if (req.offset() == null) {
                throw new ParametroInvalidoException("La estrategia OFFSET requiere 'offset'");
            }
            topico.partitions().forEach(p ->
                    nuevos.put(new TopicPartition(req.topico(), p.partition()), new OffsetAndMetadata(req.offset())));
        } else {
            Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> r = offsets(topico, spec);
            Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> fin = offsets(topico, OffsetSpec.latest());
            r.forEach((tp, info) -> nuevos.put(tp,
                    new OffsetAndMetadata(info.offset() < 0 ? fin.get(tp).offset() : info.offset())));
        }
        esperar(admin.alterConsumerGroupOffsets(groupId, nuevos).all(), "reposicionar offsets");
        log.info("Offsets de {} sobre {} reposicionados con {}: {}", groupId, req.topico(), req.estrategia(), nuevos);
        return obtenerGrupo(groupId);
    }

    public void eliminarGrupo(String groupId) {
        describirGrupo(groupId);
        try {
            admin.deleteConsumerGroups(List.of(groupId)).all().get(TIMEOUT_SEG, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof GroupNotEmptyException) {
                throw new ConflictoException("El grupo '" + groupId + "' tiene consumidores activos");
            }
            throw noDisponible("eliminar el grupo", e);
        } catch (InterruptedException | TimeoutException e) {
            throw noDisponible("eliminar el grupo", e);
        }
        log.info("Consumer group eliminado: {}", groupId);
    }

    // ===================== Validación =====================

    void validarConfiguraciones(Map<String, String> configs, int replicas) {
        List<String> errores = new ArrayList<>();
        configs.forEach((k, v) -> {
            if (!CONFIGS_PERMITIDAS.contains(k)) {
                errores.add(k + ": configuración no administrable por la API");
                return;
            }
            if (v == null || v.isBlank()) {
                errores.add(k + ": el valor es obligatorio");
                return;
            }
            switch (k) {
                case "cleanup.policy" -> { if (!CLEANUP.contains(v)) errores.add(k + ": usa delete, compact o compact,delete"); }
                case "compression.type" -> { if (!COMPRESION.contains(v)) errores.add(k + ": valor no soportado"); }
                case "message.timestamp.type" -> { if (!Set.of("CreateTime", "LogAppendTime").contains(v)) errores.add(k + ": CreateTime o LogAppendTime"); }
                case "unclean.leader.election.enable" -> { if (!Set.of("true", "false").contains(v)) errores.add(k + ": true o false"); }
                case "min.cleanable.dirty.ratio" -> {
                    try {
                        double d = Double.parseDouble(v);
                        if (d < 0 || d > 1) errores.add(k + ": entre 0 y 1");
                    } catch (NumberFormatException e) {
                        errores.add(k + ": debe ser numérico");
                    }
                }
                default -> {
                    try {
                        long n = Long.parseLong(v);
                        boolean admiteMenosUno = k.equals("retention.ms") || k.equals("retention.bytes");
                        if (n < (admiteMenosUno ? -1 : 0)) errores.add(k + ": valor fuera de rango");
                        if (k.equals("min.insync.replicas") && (n < 1 || n > replicas)) {
                            errores.add(k + ": debe estar entre 1 y el factor de replicación (" + replicas + ")");
                        }
                    } catch (NumberFormatException e) {
                        errores.add(k + ": debe ser un número entero");
                    }
                }
            }
        });
        if (!errores.isEmpty()) {
            throw new ParametroInvalidoException(String.join("; ", errores));
        }
    }

    // ===================== Apoyo =====================

    private TopicDescription describir(String nombre) {
        try {
            return admin.describeTopics(List.of(nombre)).allTopicNames().get(TIMEOUT_SEG, TimeUnit.SECONDS).get(nombre);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof UnknownTopicOrPartitionException) {
                throw new RecursoNoEncontradoException("El tópico '" + nombre + "' no existe");
            }
            throw noDisponible("describir el tópico", e);
        } catch (InterruptedException | TimeoutException e) {
            throw noDisponible("describir el tópico", e);
        }
    }

    private ConsumerGroupDescription describirGrupo(String groupId) {
        try {
            ConsumerGroupDescription d = admin.describeConsumerGroups(List.of(groupId)).all()
                    .get(TIMEOUT_SEG, TimeUnit.SECONDS).get(groupId);
            if (d == null || "DEAD".equals(d.groupState().name())) {
                throw new RecursoNoEncontradoException("El consumer group '" + groupId + "' no existe");
            }
            return d;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof GroupIdNotFoundException) {
                throw new RecursoNoEncontradoException("El consumer group '" + groupId + "' no existe");
            }
            throw noDisponible("describir el grupo", e);
        } catch (InterruptedException | TimeoutException e) {
            throw noDisponible("describir el grupo", e);
        }
    }

    private Map<String, String> configuracionesNoPorDefecto(String nombre) {
        ConfigResource recurso = new ConfigResource(ConfigResource.Type.TOPIC, nombre);
        Config config = esperar(admin.describeConfigs(List.of(recurso)).all(), "leer configuración").get(recurso);
        Map<String, String> r = new TreeMap<>();
        config.entries().stream()
                .filter(e -> e.source() == ConfigEntry.ConfigSource.DYNAMIC_TOPIC_CONFIG)
                .forEach(e -> r.put(e.name(), e.value()));
        return r;
    }

    private void alterar(String nombre, Collection<AlterConfigOp> ops) {
        ConfigResource recurso = new ConfigResource(ConfigResource.Type.TOPIC, nombre);
        try {
            admin.incrementalAlterConfigs(Map.of(recurso, ops)).all().get(TIMEOUT_SEG, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof InvalidConfigurationException
                    || e.getCause() instanceof org.apache.kafka.common.errors.InvalidRequestException) {
                throw new ParametroInvalidoException(e.getCause().getMessage());
            }
            throw noDisponible("actualizar la configuración", e);
        } catch (InterruptedException | TimeoutException e) {
            throw noDisponible("actualizar la configuración", e);
        }
    }

    private Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> offsets(TopicDescription d, OffsetSpec spec) {
        Map<TopicPartition, OffsetSpec> pedir = new HashMap<>();
        d.partitions().forEach(p -> pedir.put(new TopicPartition(d.name(), p.partition()), spec));
        return esperar(admin.listOffsets(pedir).all(), "leer offsets");
    }

    private Map<TopicPartition, Long> mensajesPorParticion(Collection<TopicDescription> topicos) {
        Map<TopicPartition, OffsetSpec> ini = new HashMap<>();
        Map<TopicPartition, OffsetSpec> fin = new HashMap<>();
        topicos.forEach(d -> d.partitions().forEach(p -> {
            TopicPartition tp = new TopicPartition(d.name(), p.partition());
            ini.put(tp, OffsetSpec.earliest());
            fin.put(tp, OffsetSpec.latest());
        }));
        var a = esperar(admin.listOffsets(ini).all(), "leer offsets");
        var b = esperar(admin.listOffsets(fin).all(), "leer offsets");
        Map<TopicPartition, Long> r = new HashMap<>();
        a.forEach((tp, info) -> r.put(tp, b.get(tp).offset() - info.offset()));
        return r;
    }

    private <T> T esperar(KafkaFuture<T> futuro, String operacion) {
        try {
            return futuro.get(TIMEOUT_SEG, TimeUnit.SECONDS);
        } catch (ExecutionException | InterruptedException | TimeoutException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw noDisponible(operacion, e);
        }
    }

    private KafkaNoDisponibleException noDisponible(String operacion, Exception e) {
        if (e instanceof InterruptedException) {
            Thread.currentThread().interrupt();
        }
        Throwable causa = e.getCause() != null ? e.getCause() : e;
        String detalle = causa.getMessage() != null ? causa.getMessage()
                : causa instanceof TimeoutException ? "tiempo de espera agotado" : causa.getClass().getSimpleName();
        return new KafkaNoDisponibleException("No se pudo " + operacion + ": " + detalle, causa);
    }
}
