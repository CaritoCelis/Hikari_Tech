package cl.duoc.pedidos360_backend.kafkaadmin.service;

import cl.duoc.pedidos360_backend.kafkaadmin.dto.ConsumerGroupInfoDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.dto.ConsumerGroupOffsetsDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.dto.TopicInfoDTO;
import cl.duoc.pedidos360_backend.kafkaadmin.dto.TopicRequestDTO;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.common.config.ConfigResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.ArrayList;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

/**
 * Servicio de administración de Kafka.
 *
 * Usa el AdminClient de Apache Kafka para crear, listar, modificar
 * y eliminar tópicos y consumer groups de forma programática.
 */
@Service
public class KafkaAdminService {

    private static final Logger log = LoggerFactory.getLogger(KafkaAdminService.class);

    private final KafkaAdmin kafkaAdmin;

    @Value("${app.kafka.default-partitions:3}")
    private int defaultParticiones;

    @Value("${app.kafka.default-replication-factor:3}")
    private short defaultReplicacion;

    public KafkaAdminService(KafkaAdmin kafkaAdmin) {
        this.kafkaAdmin = kafkaAdmin;
    }

    // ── Tópicos ──────────────────────────────────────────────────────────────

    /**
     * Lista todos los tópicos del clúster (excluye internos de Kafka).
     */
    public List<TopicInfoDTO> listarTopicos() {
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            ListTopicsOptions options = new ListTopicsOptions().listInternal(false);
            Set<String> nombres = client.listTopics(options).names().get();

            if (nombres.isEmpty()) return Collections.emptyList();

            DescribeTopicsResult descResult = client.describeTopics(new ArrayList<>(nombres));
            Map<String, TopicDescription> descriptions = descResult.allTopicNames().get();

            return descriptions.values().stream()
                    .map(td -> new TopicInfoDTO(
                            td.name(),
                            td.partitions().size(),
                            td.partitions().isEmpty() ? 0
                                    : td.partitions().get(0).replicas().size(),
                            td.isInternal(),
                            Collections.emptyMap()
                    ))
                    .collect(Collectors.toList());

        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error listando tópicos: {}", e.getMessage(), e);
            throw new RuntimeException("Error al listar tópicos: " + e.getMessage(), e);
        }
    }

    /**
     * Obtiene información detallada de un tópico, incluidas sus configuraciones.
     */
    public TopicInfoDTO obtenerTopico(String nombre) {
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            DescribeTopicsResult descResult = client.describeTopics(List.of(nombre));
            TopicDescription td = descResult.allTopicNames().get().get(nombre);

            if (td == null) throw new NoSuchElementException("Tópico no encontrado: " + nombre);

            // Obtener configuraciones del tópico
            ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, nombre);
            DescribeConfigsResult configResult = client.describeConfigs(List.of(resource));
            Config config = configResult.all().get().get(resource);

            Map<String, String> configuraciones = new HashMap<>();
            if (config != null) {
                config.entries().forEach(entry -> {
                    if (!entry.isDefault()) {
                        configuraciones.put(entry.name(), entry.value());
                    }
                });
            }

            return new TopicInfoDTO(
                    td.name(),
                    td.partitions().size(),
                    td.partitions().isEmpty() ? 0 : td.partitions().get(0).replicas().size(),
                    td.isInternal(),
                    configuraciones
            );

        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error obteniendo tópico {}: {}", nombre, e.getMessage(), e);
            throw new RuntimeException("Error al obtener tópico: " + e.getMessage(), e);
        }
    }

    /**
     * Crea un nuevo tópico con las configuraciones especificadas.
     */
    public void crearTopico(TopicRequestDTO request) {
        int particiones        = request.getParticiones() != null ? request.getParticiones() : defaultParticiones;
        short replicacion      = request.getFactorReplicacion() != null ? request.getFactorReplicacion() : defaultReplicacion;
        Map<String, String> configs = request.getConfiguraciones() != null
                ? request.getConfiguraciones() : Collections.emptyMap();

        NewTopic nuevoTopico = new NewTopic(request.getNombre(), particiones, replicacion);
        nuevoTopico.configs(configs);

        log.info("[KAFKA-ADMIN] Creando tópico: nombre={} particiones={} replicas={}",
                request.getNombre(), particiones, replicacion);

        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            client.createTopics(List.of(nuevoTopico)).all().get();
            log.info("[KAFKA-ADMIN] Tópico creado OK: {}", request.getNombre());
        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error creando tópico {}: {}", request.getNombre(), e.getMessage(), e);
            throw new RuntimeException("Error al crear tópico: " + e.getMessage(), e);
        }
    }

    /**
     * Actualiza las configuraciones de un tópico existente.
     * Solo es posible modificar configuraciones dinámicas (no particiones ni réplicas).
     */
    public void actualizarConfiguracionTopico(String nombre, Map<String, String> configuraciones) {
        ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, nombre);
        List<AlterConfigOp> ops = configuraciones.entrySet().stream()
                .map(e -> new AlterConfigOp(
                        new ConfigEntry(e.getKey(), e.getValue()),
                        AlterConfigOp.OpType.SET))
                .collect(Collectors.toList());

        log.info("[KAFKA-ADMIN] Actualizando configuración de tópico {}: {}", nombre, configuraciones);

        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            client.incrementalAlterConfigs(Map.of(resource, ops)).all().get();
            log.info("[KAFKA-ADMIN] Configuración de tópico {} actualizada OK", nombre);
        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error actualizando tópico {}: {}", nombre, e.getMessage(), e);
            throw new RuntimeException("Error al actualizar configuración del tópico: " + e.getMessage(), e);
        }
    }

    /**
     * Elimina un tópico del clúster.
     */
    public void eliminarTopico(String nombre) {
        log.info("[KAFKA-ADMIN] Eliminando tópico: {}", nombre);
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            client.deleteTopics(List.of(nombre)).all().get();
            log.info("[KAFKA-ADMIN] Tópico eliminado OK: {}", nombre);
        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error eliminando tópico {}: {}", nombre, e.getMessage(), e);
            throw new RuntimeException("Error al eliminar tópico: " + e.getMessage(), e);
        }
    }

    // ── Consumer Groups ───────────────────────────────────────────────────────

    /**
     * Lista todos los consumer groups del clúster.
     */
    public List<ConsumerGroupInfoDTO> listarConsumerGroups() {
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            Collection<ConsumerGroupListing> listings = client.listConsumerGroups().all().get();

            List<String> groupIds = listings.stream()
                    .map(ConsumerGroupListing::groupId)
                    .collect(Collectors.toList());

            if (groupIds.isEmpty()) return Collections.emptyList();

            Map<String, ConsumerGroupDescription> descriptions =
                    client.describeConsumerGroups(groupIds).all().get();

            return descriptions.values().stream()
                    .map(d -> new ConsumerGroupInfoDTO(
                            d.groupId(),
                            d.state().toString(),
                            d.members().size(),
                            d.partitionAssignor()
                    ))
                    .collect(Collectors.toList());

        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error listando consumer groups: {}", e.getMessage(), e);
            throw new RuntimeException("Error al listar consumer groups: " + e.getMessage(), e);
        }
    }

    /**
     * Obtiene información de un consumer group específico.
     */
    public ConsumerGroupInfoDTO obtenerConsumerGroup(String groupId) {
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            Map<String, ConsumerGroupDescription> descriptions =
                    client.describeConsumerGroups(List.of(groupId)).all().get();

            ConsumerGroupDescription desc = descriptions.get(groupId);
            if (desc == null) throw new NoSuchElementException("Consumer group no encontrado: " + groupId);

            return new ConsumerGroupInfoDTO(
                    desc.groupId(),
                    desc.state().toString(),
                    desc.members().size(),
                    desc.partitionAssignor()
            );

        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error obteniendo consumer group {}: {}", groupId, e.getMessage(), e);
            throw new RuntimeException("Error al obtener consumer group: " + e.getMessage(), e);
        }
    }

    /**
     * Elimina un consumer group (debe estar vacío / en estado Empty o Dead).
     */
    public void eliminarConsumerGroup(String groupId) {
        log.info("[KAFKA-ADMIN] Eliminando consumer group: {}", groupId);
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            client.deleteConsumerGroups(List.of(groupId)).all().get();
            log.info("[KAFKA-ADMIN] Consumer group eliminado OK: {}", groupId);
        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error eliminando consumer group {}: {}", groupId, e.getMessage(), e);
            throw new RuntimeException("Error al eliminar consumer group: " + e.getMessage(), e);
        }
    }

    // ── Offsets / Lag ─────────────────────────────────────────────────────────

    /**
     * Calcula los offsets confirmados, el offset final de cada partición
     * y el lag resultante para un consumer group dado.
     *
     * El lag (offsetFin - offsetCommited) indica cuántos mensajes tiene
     * pendientes de procesar el grupo. Un lag alto alerta sobre consumidores
     * lentos o caídos que se están quedando atrás.
     */
    public ConsumerGroupOffsetsDTO obtenerOffsets(String groupId) {
        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {

            // 1. Obtener offsets confirmados por el consumer group
            Map<TopicPartition, OffsetAndMetadata> committedOffsets =
                    client.listConsumerGroupOffsets(groupId)
                            .partitionsToOffsetAndMetadata().get();

            if (committedOffsets.isEmpty()) {
                return new ConsumerGroupOffsetsDTO(groupId, 0L, Collections.emptyList());
            }

            // 2. Obtener el offset final (Log End Offset) de cada partición
            Map<TopicPartition, Long> endOffsets =
                    client.listOffsets(
                            committedOffsets.keySet().stream()
                                    .collect(Collectors.toMap(
                                            tp -> tp,
                                            tp -> OffsetSpec.latest()
                                    ))
                    ).all().get()
                    .entrySet().stream()
                    .collect(Collectors.toMap(
                            Map.Entry::getKey,
                            e -> e.getValue().offset()
                    ));

            // 3. Calcular lag por partición
            List<ConsumerGroupOffsetsDTO.ParticionOffsetDTO> particiones = new ArrayList<>();
            long lagTotal = 0L;

            for (Map.Entry<TopicPartition, OffsetAndMetadata> entry : committedOffsets.entrySet()) {
                TopicPartition tp       = entry.getKey();
                long committed          = entry.getValue().offset();
                long end                = endOffsets.getOrDefault(tp, committed);
                long lag                = Math.max(0, end - committed);
                lagTotal               += lag;

                particiones.add(new ConsumerGroupOffsetsDTO.ParticionOffsetDTO(
                        tp.topic(), tp.partition(), committed, end, lag
                ));
            }

            // Ordenar por tópico y luego por partición para facilitar la lectura
            particiones.sort((a, b) -> {
                int cmp = a.getTopico().compareTo(b.getTopico());
                return cmp != 0 ? cmp : Integer.compare(a.getParticion(), b.getParticion());
            });

            return new ConsumerGroupOffsetsDTO(groupId, lagTotal, particiones);

        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error obteniendo offsets del grupo {}: {}", groupId, e.getMessage(), e);
            throw new RuntimeException("Error al obtener offsets: " + e.getMessage(), e);
        }
    }

    // ── Cluster ───────────────────────────────────────────────────────────────

    /**
     * Retorna información general del clúster Kafka.
     */
    public Map<String, Object> obtenerInfoCluster() {        try (AdminClient client = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            DescribeClusterResult clusterResult = client.describeCluster();

            String clusterId   = clusterResult.clusterId().get();
            int    numBrokers  = clusterResult.nodes().get().size();
            int    controllerId = clusterResult.controller().get() != null
                    ? clusterResult.controller().get().id() : -1;

            Map<String, Object> info = new LinkedHashMap<>();
            info.put("clusterId", clusterId);
            info.put("numeroBrokers", numBrokers);
            info.put("controllerBrokerId", controllerId);
            return info;

        } catch (InterruptedException | ExecutionException e) {
            log.error("[KAFKA-ADMIN] Error obteniendo info del clúster: {}", e.getMessage(), e);
            throw new RuntimeException("Error al obtener info del clúster: " + e.getMessage(), e);
        }
    }
}
