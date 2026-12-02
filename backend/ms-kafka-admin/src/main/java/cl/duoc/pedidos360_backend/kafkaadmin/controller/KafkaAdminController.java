package cl.duoc.pedidos360_backend.kafkaadmin.controller;

import cl.duoc.pedidos360_backend.kafkaadmin.dto.ConsumerGroupInfoDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.dto.ConsumerGroupOffsetsDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.dto.TopicInfoDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.dto.TopicRequestDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.service.KafkaAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Controlador REST de administración de Kafka.
 *
 * Expone endpoints para gestionar tópicos, consumer groups y
 * consultar el estado del clúster.
 *
 * Base path: /kafka-admin
 */
@RestController
@RequestMapping("/kafka-admin")
@Tag(name = "Kafka Admin", description = "Administración de tópicos, consumer groups y clúster Kafka")
public class KafkaAdminController {

    private final KafkaAdminService service;

    public KafkaAdminController(KafkaAdminService service) {
        this.service = service;
    }

    // ── Tópicos ──────────────────────────────────────────────────────────────

    @GetMapping("/topics")
    @Operation(summary = "Listar tópicos", description = "Retorna todos los tópicos del clúster (sin los internos de Kafka)")
    public ResponseEntity<List<TopicInfoDTO>> listarTopicos() {
        return ResponseEntity.ok(service.listarTopicos());
    }

    @GetMapping("/topics/{nombre}")
    @Operation(summary = "Obtener tópico", description = "Retorna información detallada y configuraciones de un tópico")
    public ResponseEntity<TopicInfoDTO> obtenerTopico(@PathVariable String nombre) {
        return ResponseEntity.ok(service.obtenerTopico(nombre));
    }

    @PostMapping("/topics")
    @Operation(summary = "Crear tópico", description = "Crea un nuevo tópico con particiones, réplicas y configuraciones especificadas")
    public ResponseEntity<Map<String, String>> crearTopico(@Valid @RequestBody TopicRequestDTO request) {
        service.crearTopico(request);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Tópico creado exitosamente",
                "topico", request.getNombre()
        ));
    }

    @PatchMapping("/topics/{nombre}/config")
    @Operation(summary = "Actualizar configuración de tópico",
               description = "Actualiza configuraciones dinámicas (retention.ms, cleanup.policy, etc.)")
    public ResponseEntity<Map<String, String>> actualizarConfiguracion(
            @PathVariable String nombre,
            @RequestBody Map<String, String> configuraciones) {
        service.actualizarConfiguracionTopico(nombre, configuraciones);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Configuración actualizada exitosamente",
                "topico", nombre
        ));
    }

    @DeleteMapping("/topics/{nombre}")
    @Operation(summary = "Eliminar tópico", description = "Elimina un tópico del clúster (acción irreversible)")
    public ResponseEntity<Map<String, String>> eliminarTopico(@PathVariable String nombre) {
        service.eliminarTopico(nombre);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Tópico eliminado exitosamente",
                "topico", nombre
        ));
    }

    // ── Consumer Groups ───────────────────────────────────────────────────────

    @GetMapping("/consumer-groups")
    @Operation(summary = "Listar consumer groups", description = "Retorna todos los consumer groups registrados en el clúster")
    public ResponseEntity<List<ConsumerGroupInfoDTO>> listarConsumerGroups() {
        return ResponseEntity.ok(service.listarConsumerGroups());
    }

    @GetMapping("/consumer-groups/{groupId}")
    @Operation(summary = "Obtener consumer group", description = "Retorna información de un consumer group específico")
    public ResponseEntity<ConsumerGroupInfoDTO> obtenerConsumerGroup(@PathVariable String groupId) {
        return ResponseEntity.ok(service.obtenerConsumerGroup(groupId));
    }

    @DeleteMapping("/consumer-groups/{groupId}")
    @Operation(summary = "Eliminar consumer group",
               description = "Elimina un consumer group (debe estar en estado Empty o Dead)")
    public ResponseEntity<Map<String, String>> eliminarConsumerGroup(@PathVariable String groupId) {
        service.eliminarConsumerGroup(groupId);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Consumer group eliminado exitosamente",
                "groupId", groupId
        ));
    }

    @GetMapping("/consumer-groups/{groupId}/offsets")
    @Operation(summary = "Offsets y lag del consumer group",
               description = "Muestra offset commiteado, offset final y lag por partición. " +
                             "Un lag alto indica consumidores lentos o caídos.")
    public ResponseEntity<ConsumerGroupOffsetsDTO> obtenerOffsets(@PathVariable String groupId) {
        return ResponseEntity.ok(service.obtenerOffsets(groupId));
    }

    // ── Cluster ───────────────────────────────────────────────────────────────

    @GetMapping("/cluster")
    @Operation(summary = "Información del clúster",
               description = "Retorna clusterId, número de brokers y broker controlador")
    public ResponseEntity<Map<String, Object>> infoCluster() {
        return ResponseEntity.ok(service.obtenerInfoCluster());
    }
}
