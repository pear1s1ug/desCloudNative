package com.backend.controller;

import com.backend.dto.ActualizarConfigRequest;
import com.backend.dto.AumentarParticionesRequest;
import com.backend.dto.CrearTopicoRequest;
import com.backend.dto.ResetOffsetsRequest;
import com.backend.dto.Respuestas;
import com.backend.dto.Validaciones;
import com.backend.service.KafkaAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API REST para administrar Kafka. Requiere JWT con rol Admin.
 * El controlador valida la entrada y delega en KafkaAdminService.
 */
@RestController
@Validated
@RequestMapping("/api/admin/kafka")
@Tag(name = "Administración de Kafka", description = "Clúster, tópicos, configuraciones y consumer groups")
public class KafkaAdminController {

    private final KafkaAdminService service;

    public KafkaAdminController(KafkaAdminService service) {
        this.service = service;
    }

    // ---------- Clúster ----------

    @Operation(summary = "Brokers del clúster y controlador")
    @GetMapping("/cluster")
    public Respuestas.Cluster cluster() {
        return service.cluster();
    }

    // ---------- Tópicos ----------

    @Operation(summary = "Listar tópicos", description = "Con internos=true incluye __consumer_offsets")
    @GetMapping("/topicos")
    public List<Respuestas.TopicoResumen> listarTopicos(@RequestParam(defaultValue = "false") boolean internos) {
        return service.listarTopicos(internos);
    }

    @Operation(summary = "Detalle de un tópico", description = "Particiones (líder, réplicas, ISR, offsets) y configuraciones propias")
    @GetMapping("/topicos/{nombre}")
    public Respuestas.Topico obtenerTopico(@PathVariable @Pattern(regexp = Validaciones.NOMBRE_O_INTERNO,
            message = Validaciones.MENSAJE_NOMBRE) String nombre) {
        return service.obtenerTopico(nombre);
    }

    @Operation(summary = "Crear un tópico", description = "Por defecto 3 particiones y 3 réplicas")
    @PostMapping("/topicos")
    public ResponseEntity<Respuestas.Topico> crearTopico(@Valid @RequestBody CrearTopicoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearTopico(request));
    }

    @Operation(summary = "Modificar configuraciones", description = "retention.ms, cleanup.policy, min.insync.replicas...")
    @PatchMapping("/topicos/{nombre}/configuraciones")
    public Respuestas.Topico actualizarConfiguraciones(
            @PathVariable @Pattern(regexp = Validaciones.NOMBRE, message = Validaciones.MENSAJE_NOMBRE) String nombre,
            @Valid @RequestBody ActualizarConfigRequest request) {
        return service.actualizarConfiguraciones(nombre, request.configuraciones());
    }

    @Operation(summary = "Restablecer una configuración", description = "El tópico vuelve al valor por defecto del broker")
    @DeleteMapping("/topicos/{nombre}/configuraciones/{clave}")
    public Respuestas.Topico restablecerConfiguracion(
            @PathVariable @Pattern(regexp = Validaciones.NOMBRE, message = Validaciones.MENSAJE_NOMBRE) String nombre,
            @PathVariable String clave) {
        return service.restablecerConfiguracion(nombre, clave);
    }

    @Operation(summary = "Aumentar particiones", description = "Kafka no permite reducirlas")
    @PostMapping("/topicos/{nombre}/particiones")
    public Respuestas.Topico aumentarParticiones(
            @PathVariable @Pattern(regexp = Validaciones.NOMBRE, message = Validaciones.MENSAJE_NOMBRE) String nombre,
            @Valid @RequestBody AumentarParticionesRequest request) {
        return service.aumentarParticiones(nombre, request.total());
    }

    @Operation(summary = "Eliminar un tópico", description = "Los tópicos del sistema están protegidos (409)")
    @DeleteMapping("/topicos/{nombre}")
    public ResponseEntity<Void> eliminarTopico(
            @PathVariable @Pattern(regexp = Validaciones.NOMBRE, message = Validaciones.MENSAJE_NOMBRE) String nombre) {
        service.eliminarTopico(nombre);
        return ResponseEntity.noContent().build();
    }

    // ---------- Consumer groups ----------

    @Operation(summary = "Listar consumer groups")
    @GetMapping("/grupos")
    public List<Respuestas.GrupoResumen> listarGrupos() {
        return service.listarGrupos();
    }

    @Operation(summary = "Detalle de un grupo", description = "Miembros, particiones asignadas, offsets y lag")
    @GetMapping("/grupos/{groupId}")
    public Respuestas.Grupo obtenerGrupo(@PathVariable String groupId) {
        return service.obtenerGrupo(groupId);
    }

    @Operation(summary = "Reposicionar offsets", description = "Solo con el grupo detenido (sin miembros)")
    @PostMapping("/grupos/{groupId}/offsets")
    public Respuestas.Grupo reposicionarOffsets(@PathVariable String groupId,
                                                @Valid @RequestBody ResetOffsetsRequest request) {
        return service.reposicionarOffsets(groupId, request);
    }

    @Operation(summary = "Eliminar un consumer group", description = "Solo si no tiene consumidores activos")
    @DeleteMapping("/grupos/{groupId}")
    public ResponseEntity<Void> eliminarGrupo(@PathVariable String groupId) {
        service.eliminarGrupo(groupId);
        return ResponseEntity.noContent().build();
    }
}
