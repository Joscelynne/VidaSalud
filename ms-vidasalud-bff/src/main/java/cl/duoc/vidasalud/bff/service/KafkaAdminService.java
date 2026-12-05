package cl.duoc.vidasalud.bff.service;

import cl.duoc.vidasalud.bff.config.KafkaProperties;
import cl.duoc.vidasalud.bff.dto.kafka.*;
import cl.duoc.vidasalud.bff.event.AtencionMetricaEvent;
import cl.duoc.vidasalud.bff.event.TelemetriaClinicaEvent;
import cl.duoc.vidasalud.bff.producer.AtencionMetricaProducer;
import cl.duoc.vidasalud.bff.producer.TelemetriaClinicaProducer;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.errors.InvalidConfigurationException;
import org.apache.kafka.common.errors.InvalidReplicationFactorException;
import org.apache.kafka.common.errors.InvalidTopicException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Servicio de administración para Apache Kafka en VidaSalud (EP5 / EP6).
 */
@Slf4j
@Service
public class KafkaAdminService {

    private final AdminClient adminClient;
    private final KafkaProperties properties;
    private final AtencionMetricaProducer atencionMetricaProducer;
    private final TelemetriaClinicaProducer telemetriaClinicaProducer;
    private final KafkaListenerEndpointRegistry listenerEndpointRegistry;

    private static final int TIMEOUT_SECONDS = 5;

    public KafkaAdminService(AdminClient adminClient,
                             KafkaProperties properties,
                             AtencionMetricaProducer atencionMetricaProducer,
                             TelemetriaClinicaProducer telemetriaClinicaProducer) {
        this(adminClient, properties, atencionMetricaProducer, telemetriaClinicaProducer, null);
    }

    @Autowired
    public KafkaAdminService(@Nullable AdminClient adminClient,
                             KafkaProperties properties,
                             AtencionMetricaProducer atencionMetricaProducer,
                             TelemetriaClinicaProducer telemetriaClinicaProducer,
                             @Nullable KafkaListenerEndpointRegistry listenerEndpointRegistry) {
        this.adminClient = adminClient;
        this.properties = properties;
        this.atencionMetricaProducer = atencionMetricaProducer;
        this.telemetriaClinicaProducer = telemetriaClinicaProducer;
        this.listenerEndpointRegistry = listenerEndpointRegistry;
    }

    private AdminClient requireAdminClient() {
        if (adminClient == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "El cliente administrativo de Kafka está deshabilitado en este perfil");
        }
        return adminClient;
    }

    public List<KafkaTopicSummaryDto> listTopics() {
        try {
            ListTopicsResult listTopicsResult = adminClient.listTopics(new ListTopicsOptions().listInternal(false));
            Set<String> topicNames = listTopicsResult.names().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (topicNames.isEmpty()) {
                return Collections.emptyList();
            }

            Map<String, TopicDescription> descriptions = adminClient.describeTopics(topicNames)
                    .allTopicNames().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            List<KafkaTopicSummaryDto> summaries = new ArrayList<>();
            for (String topicName : topicNames) {
                TopicDescription desc = descriptions.get(topicName);
                int partitions = desc != null ? desc.partitions().size() : 0;
                int replicationFactor = (desc != null && !desc.partitions().isEmpty())
                        ? desc.partitions().get(0).replicas().size()
                        : 0;

                boolean isProtected = properties.isProtectedTopic(topicName);
                String retentionMs = "default";
                String cleanupPolicy = "default";
                Map<String, String> keyConfigs = new HashMap<>();

                try {
                    ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, topicName);
                    Map<ConfigResource, Config> configs = adminClient.describeConfigs(List.of(resource))
                            .all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    Config config = configs.get(resource);
                    if (config != null) {
                        if (config.get(TopicConfig.RETENTION_MS_CONFIG) != null) {
                            retentionMs = config.get(TopicConfig.RETENTION_MS_CONFIG).value();
                            keyConfigs.put("retention.ms", retentionMs);
                        }
                        if (config.get(TopicConfig.CLEANUP_POLICY_CONFIG) != null) {
                            cleanupPolicy = config.get(TopicConfig.CLEANUP_POLICY_CONFIG).value();
                            keyConfigs.put("cleanup.policy", cleanupPolicy);
                        }
                    }
                } catch (Exception ex) {
                    log.debug("No se pudieron obtener configuraciones detalladas para [{}]: {}", topicName, ex.getMessage());
                }

                summaries.add(KafkaTopicSummaryDto.builder()
                        .name(topicName)
                        .partitions(partitions)
                        .replicationFactor(replicationFactor)
                        .isProtected(isProtected)
                        .retentionMs(retentionMs)
                        .cleanupPolicy(cleanupPolicy)
                        .keyConfigs(keyConfigs)
                        .build());
            }

            summaries.sort(Comparator.comparing(KafkaTopicSummaryDto::getName));
            return summaries;

        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("[KAFKA-ADMIN] Interrupción al listar tópicos de Kafka: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo conectar con el clúster de Kafka para listar tópicos: " + ex.getMessage(), ex);
        } catch (ExecutionException | TimeoutException ex) {
            log.error("[KAFKA-ADMIN] Error al listar tópicos de Kafka: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo conectar con el clúster de Kafka para listar tópicos: " + ex.getMessage(), ex);
        }
    }

    public KafkaTopicDetailDto getTopicDetail(String topicName) {
        if (topicName == null || topicName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del tópico no puede estar vacío");
        }

        try {
            Map<String, TopicDescription> descriptions = adminClient.describeTopics(List.of(topicName.trim()))
                    .allTopicNames().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            TopicDescription desc = descriptions.get(topicName.trim());
            if (desc == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El tópico " + topicName + " no existe");
            }

            List<KafkaTopicDetailDto.PartitionDetail> partitionDetails = desc.partitions().stream()
                    .map(p -> KafkaTopicDetailDto.PartitionDetail.builder()
                            .partitionId(p.partition())
                            .leaderNodeId(p.leader() != null ? p.leader().id() : null)
                            .replicaNodeIds(p.replicas().stream().map(Node::id).collect(Collectors.toList()))
                            .inSyncReplicaNodeIds(p.isr().stream().map(Node::id).collect(Collectors.toList()))
                            .build())
                    .collect(Collectors.toList());

            int replFactor = !desc.partitions().isEmpty() ? desc.partitions().get(0).replicas().size() : 0;

            Map<String, String> configMap = new HashMap<>();
            try {
                ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, topicName.trim());
                Map<ConfigResource, Config> configs = adminClient.describeConfigs(List.of(resource))
                        .all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                Config config = configs.get(resource);
                if (config != null) {
                    config.entries().forEach(entry -> configMap.put(entry.name(), entry.value()));
                }
            } catch (Exception ex) {
                log.debug("No se pudieron leer configs del tópico {}: {}", topicName, ex.getMessage());
            }

            return KafkaTopicDetailDto.builder()
                    .name(desc.name())
                    .partitionsCount(desc.partitions().size())
                    .replicationFactor(replFactor)
                    .isProtected(properties.isProtectedTopic(topicName.trim()))
                    .partitions(partitionDetails)
                    .configuration(configMap)
                    .build();

        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Consulta interrumpida para el tópico " + topicName, ex);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof UnknownTopicOrPartitionException) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "El tópico '" + topicName + "' no existe en Kafka", ex);
            }
            log.error("[KAFKA-ADMIN] Error al describir tópico [{}]: {}", topicName, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo consultar el tópico " + topicName + ": " + ex.getMessage(), ex);
        } catch (TimeoutException ex) {
            log.error("[KAFKA-ADMIN] Timeout describiendo tópico [{}]: {}", topicName, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Timeout conectando al clúster Kafka para tópico " + topicName, ex);
        }
    }

    public KafkaOperationResponse createTopic(CreateKafkaTopicRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del tópico es requerido");
        }

        String name = request.getName().trim();

        try {
            Set<String> existing = adminClient.listTopics().names().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (existing.contains(name)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El tópico " + name + " ya existe en el clúster");
            }

            NewTopic newTopic = new NewTopic(name, request.getPartitions(), request.getReplicationFactor());

            Map<String, String> configs = new HashMap<>();
            if (request.getRetentionMs() != null) {
                configs.put(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(request.getRetentionMs()));
            }
            if (request.getCleanupPolicy() != null && !request.getCleanupPolicy().isBlank()) {
                configs.put(TopicConfig.CLEANUP_POLICY_CONFIG, request.getCleanupPolicy().trim().toLowerCase());
            }
            if (request.getAdditionalConfigs() != null) {
                request.getAdditionalConfigs().forEach((k, v) -> {
                    if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                        configs.put(k.trim(), v.trim());
                    }
                });
            }

            newTopic.configs(configs);
            adminClient.createTopics(List.of(newTopic)).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            log.info("[KAFKA-ADMIN] Tópico creado administrativamente: [{}], particiones [{}], réplicas [{}]",
                    name, request.getPartitions(), request.getReplicationFactor());

            return KafkaOperationResponse.builder()
                    .status("SUCCESS")
                    .message("Tópico '" + name + "' creado exitosamente con " + request.getPartitions() +
                            " particiones y factor de réplica " + request.getReplicationFactor())
                    .timestamp(Instant.now())
                    .details(Map.of(
                            "topic", name,
                            "partitions", request.getPartitions(),
                            "replicationFactor", request.getReplicationFactor(),
                            "configs", configs
                    ))
                    .build();

        } catch (ResponseStatusException rse) {
            throw rse;
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof InvalidConfigurationException
                    || cause instanceof InvalidReplicationFactorException
                    || cause instanceof InvalidTopicException) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Parámetros inválidos al crear tópico: " + cause.getMessage(), ex);
            }
            log.error("[KAFKA-ADMIN] Error al crear tópico [{}]: {}", name, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Error al crear tópico en Kafka: " + ex.getMessage(), ex);
        } catch (Exception ex) {
            log.error("[KAFKA-ADMIN] Error al crear tópico [{}]: {}", name, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Error al crear tópico en Kafka: " + ex.getMessage(), ex);
        }
    }

    public KafkaOperationResponse alterTopicConfig(String topicName, AlterKafkaTopicConfigRequest request) {
        if (topicName == null || topicName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del tópico no puede estar vacío");
        }
        if (request == null || request.getConfigs() == null || request.getConfigs().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe indicar al menos una configuración");
        }

        String name = topicName.trim();
        ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, name);

        List<AlterConfigOp> operations = request.getConfigs().entrySet().stream()
                .filter(e -> e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null && !e.getValue().isBlank())
                .map(e -> new AlterConfigOp(new ConfigEntry(e.getKey().trim(), e.getValue().trim()), AlterConfigOp.OpType.SET))
                .collect(Collectors.toList());

        if (operations.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las configuraciones indicadas no pueden estar en blanco");
        }

        try {
            adminClient.incrementalAlterConfigs(Map.of(resource, operations)).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.info("[KAFKA-ADMIN] Configuraciones modificadas para tópico [{}]: {}", name, request.getConfigs());

            return KafkaOperationResponse.builder()
                    .status("SUCCESS")
                    .message("Configuración actualizada exitosamente para el tópico '" + name + "'")
                    .timestamp(Instant.now())
                    .details(Map.of("topic", name, "updatedConfigs", request.getConfigs()))
                    .build();

        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof UnknownTopicOrPartitionException) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El tópico '" + name + "' no existe", ex);
            }
            if (cause instanceof InvalidConfigurationException) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Configuración inválida para tópico '" + name + "': " + cause.getMessage(), ex);
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo actualizar la configuración del tópico " + name + ": " + ex.getMessage(), ex);
        } catch (Exception ex) {
            log.error("[KAFKA-ADMIN] Error al alterar configs de [{}]: {}", name, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo actualizar la configuración del tópico " + name + ": " + ex.getMessage(), ex);
        }
    }

    public KafkaOperationResponse deleteTopic(String topicName) {
        if (topicName == null || topicName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del tópico no puede estar vacío");
        }

        String name = topicName.trim();

        if (properties.isProtectedTopic(name)) {
            log.warn("[KAFKA-ADMIN] Intento denegado de eliminación para el tópico protegido [{}]", name);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "El tópico '" + name + "' es un recurso esencial protegido de VidaSalud y no puede ser eliminado");
        }

        try {
            adminClient.deleteTopics(List.of(name)).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.warn("[KAFKA-ADMIN] Tópico eliminado administrativamente: [{}]", name);

            return KafkaOperationResponse.builder()
                    .status("SUCCESS")
                    .message("Tópico '" + name + "' eliminado exitosamente del clúster")
                    .timestamp(Instant.now())
                    .details(Map.of("topic", name))
                    .build();

        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof UnknownTopicOrPartitionException) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El tópico '" + name + "' no existe", ex);
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo eliminar el tópico " + name + ": " + ex.getMessage(), ex);
        } catch (Exception ex) {
            log.error("[KAFKA-ADMIN] Error al eliminar tópico [{}]: {}", name, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo eliminar el tópico " + name + ": " + ex.getMessage(), ex);
        }
    }

    public List<KafkaConsumerGroupDto> listConsumerGroups() {
        try {
            Collection<ConsumerGroupListing> groupListings = adminClient.listConsumerGroups().all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (groupListings.isEmpty()) {
                return Collections.emptyList();
            }

            List<String> groupIds = groupListings.stream().map(ConsumerGroupListing::groupId).collect(Collectors.toList());

            Map<String, ConsumerGroupDescription> descriptions = adminClient.describeConsumerGroups(groupIds)
                    .all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            List<KafkaConsumerGroupDto> result = new ArrayList<>();

            for (String groupId : groupIds) {
                ConsumerGroupDescription desc = descriptions.get(groupId);
                String state = desc != null ? desc.state().toString() : "UNKNOWN";
                int members = desc != null ? desc.members().size() : 0;

                Map<TopicPartition, OffsetAndMetadata> groupOffsets = adminClient.listConsumerGroupOffsets(groupId)
                        .partitionsToOffsetAndMetadata().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

                // Combinar particiones con offset comprometido + particiones asignadas actualmente a miembros activos
                Set<TopicPartition> allPartitions = new TreeSet<>(
                        Comparator.comparing(TopicPartition::topic).thenComparingInt(TopicPartition::partition)
                );
                if (groupOffsets != null) {
                    allPartitions.addAll(groupOffsets.keySet());
                }
                if (desc != null) {
                    for (MemberDescription member : desc.members()) {
                        if (member.assignment() != null && member.assignment().topicPartitions() != null) {
                            allPartitions.addAll(member.assignment().topicPartitions());
                        }
                    }
                }

                long totalLag = 0;
                List<KafkaConsumerGroupDto.GroupPartitionAssignment> partitionAssignments = new ArrayList<>();

                if (!allPartitions.isEmpty()) {
                    Map<TopicPartition, OffsetSpec> latestSpecs = allPartitions.stream()
                            .collect(Collectors.toMap(tp -> tp, tp -> OffsetSpec.latest()));
                    Map<TopicPartition, OffsetSpec> earliestSpecs = allPartitions.stream()
                            .collect(Collectors.toMap(tp -> tp, tp -> OffsetSpec.earliest()));

                    Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> endOffsets =
                            adminClient.listOffsets(latestSpecs).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> earliestOffsets =
                            adminClient.listOffsets(earliestSpecs).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

                    for (TopicPartition tp : allPartitions) {
                        OffsetAndMetadata committed = groupOffsets != null ? groupOffsets.get(tp) : null;
                        long baseOffset = earliestOffsets.containsKey(tp) ? earliestOffsets.get(tp).offset() : 0L;
                        long currentOffset = committed != null ? committed.offset() : baseOffset;
                        long endOffset = endOffsets.containsKey(tp) ? endOffsets.get(tp).offset() : currentOffset;
                        long lag = Math.max(0, endOffset - currentOffset);
                        totalLag += lag;

                        String memberId = "-";
                        String clientId = "-";
                        String host = "-";
                        if (desc != null) {
                            for (MemberDescription member : desc.members()) {
                                if (member.assignment() != null && member.assignment().topicPartitions().contains(tp)) {
                                    memberId = member.consumerId();
                                    clientId = member.clientId();
                                    host = member.host();
                                    break;
                                }
                            }
                        }

                        partitionAssignments.add(KafkaConsumerGroupDto.GroupPartitionAssignment.builder()
                                .topic(tp.topic())
                                .partition(tp.partition())
                                .currentOffset(currentOffset)
                                .logEndOffset(endOffset)
                                .lag(lag)
                                .memberId(memberId)
                                .clientId(clientId)
                                .host(host)
                                .build());
                    }
                }

                result.add(KafkaConsumerGroupDto.builder()
                        .groupId(groupId)
                        .state(state)
                        .protocolType(desc != null && desc.partitionAssignor() != null ? desc.partitionAssignor() : "consumer")
                        .membersCount(members)
                        .totalLag(totalLag)
                        .partitions(partitionAssignments)
                        .build());
            }

            result.sort(Comparator.comparing(KafkaConsumerGroupDto::getGroupId));
            return result;

        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("[KAFKA-ADMIN] Interrupción al inspeccionar consumer groups: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudieron inspeccionar los consumer groups de Kafka: " + ex.getMessage(), ex);
        } catch (ExecutionException | TimeoutException ex) {
            log.error("[KAFKA-ADMIN] Error al inspeccionar consumer groups: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudieron inspeccionar los consumer groups de Kafka: " + ex.getMessage(), ex);
        }
    }

    public KafkaOperationResponse stopConsumerGroup(String groupId) {
        return toggleConsumerGroup(groupId, false);
    }

    public KafkaOperationResponse startConsumerGroup(String groupId) {
        return toggleConsumerGroup(groupId, true);
    }

    private KafkaOperationResponse toggleConsumerGroup(String groupId, boolean start) {
        if (groupId == null || groupId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El identificador del consumer group es requerido");
        }
        if (listenerEndpointRegistry == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Registro de listeners Kafka no disponible en este entorno");
        }

        String id = groupId.trim();
        int matched = 0;
        for (MessageListenerContainer container : listenerEndpointRegistry.getListenerContainers()) {
            String containerGroup = container.getGroupId();
            if (id.equals(containerGroup)) {
                matched++;
                if (start) {
                    if (!container.isRunning()) {
                        container.start();
                    }
                } else {
                    if (container.isRunning()) {
                        container.stop();
                    }
                }
            }
        }

        if (matched == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "El grupo '" + id + "' no tiene consumidores embebidos registrados en este BFF");
        }

        log.warn("[KAFKA-ADMIN] Consumidores del grupo [{}] {}", id, start ? "REANUDADOS (STABLE)" : "DETENIDOS (EMPTY)");
        return KafkaOperationResponse.builder()
                .status("SUCCESS")
                .message("Consumidores del grupo '" + id + "' " + (start ? "reanudados" : "detenidos") + " correctamente")
                .timestamp(Instant.now())
                .details(Map.of("groupId", id, "running", start, "containersUpdated", matched))
                .build();
    }

    public KafkaOperationResponse resetConsumerGroupOffsets(String groupId, ResetConsumerGroupOffsetsRequest request) {
        if (groupId == null || groupId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El identificador del consumer group es requerido");
        }
        if (request == null || !request.isConfirmed()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirme explícitamente el reinicio de offsets");
        }

        String strategy = request.getStrategy() == null ? "" : request.getStrategy().trim().toUpperCase(Locale.ROOT);
        if (!"EARLIEST".equals(strategy) && !"LATEST".equals(strategy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La estrategia debe ser EARLIEST o LATEST");
        }

        String id = groupId.trim();
        try {
            Map<String, ConsumerGroupDescription> descriptions = adminClient.describeConsumerGroups(List.of(id))
                    .all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            ConsumerGroupDescription description = descriptions.get(id);
            if (description == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe el consumer group '" + id + "'");
            }

            String state = description.state().toString();
            if (!"EMPTY".equals(state) && !"DEAD".equals(state)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El consumer group debe estar detenido (EMPTY o DEAD) antes de reiniciar offsets; estado actual: " + state);
            }

            Map<TopicPartition, OffsetAndMetadata> committedOffsets = adminClient.listConsumerGroupOffsets(id)
                    .partitionsToOffsetAndMetadata().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            Set<TopicPartition> targetPartitions = new HashSet<>(committedOffsets.keySet());
            if (targetPartitions.isEmpty()) {
                String fallbackTopic = resolveTopicForGroup(id);
                if (fallbackTopic != null) {
                    TopicDescription td = adminClient.describeTopics(List.of(fallbackTopic))
                            .allTopicNames().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).get(fallbackTopic);
                    if (td != null) {
                        td.partitions().forEach(p -> targetPartitions.add(new TopicPartition(fallbackTopic, p.partition())));
                    }
                }
            }

            if (targetPartitions.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El grupo no tiene particiones ni offsets comprometidos para reiniciar");
            }

            Map<TopicPartition, OffsetSpec> offsetSpecs = targetPartitions.stream()
                    .collect(Collectors.toMap(tp -> tp, tp -> "EARLIEST".equals(strategy) ? OffsetSpec.earliest() : OffsetSpec.latest()));
            Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> targetOffsets = adminClient.listOffsets(offsetSpecs)
                    .all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            Map<TopicPartition, OffsetAndMetadata> offsetsToApply = new HashMap<>();
            targetOffsets.forEach((partition, info) -> offsetsToApply.put(partition, new OffsetAndMetadata(info.offset())));

            adminClient.alterConsumerGroupOffsets(id, offsetsToApply).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.warn("[KAFKA-ADMIN] Offsets del grupo [{}] reiniciados a {} en {} particiones", id, strategy, offsetsToApply.size());

            return KafkaOperationResponse.builder()
                    .status("SUCCESS")
                    .message("Offsets del grupo '" + id + "' reiniciados a " + strategy + " en " + offsetsToApply.size() + " particiones")
                    .timestamp(Instant.now())
                    .details(Map.of("groupId", id, "strategy", strategy, "partitionsUpdated", offsetsToApply.size()))
                    .build();
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Se interrumpió el reinicio de offsets del grupo '" + id + "'", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudieron reiniciar los offsets del grupo '" + id + "': " + ex.getMessage(), ex);
        }
    }

    private String resolveTopicForGroup(String groupId) {
        if (properties.getConsumerGroups() == null || properties.getTopics() == null) return null;
        if (groupId.equals(properties.getConsumerGroups().getAnaliticaGroup())) {
            return properties.getTopics().getAtencionesStream();
        }
        if (groupId.equals(properties.getConsumerGroups().getAlertasGroup())) {
            return properties.getTopics().getTelemetriaStream();
        }
        return null;
    }

    public KafkaOperationResponse publishTestEvent(PublishTestKafkaEventRequest request) {
        if (request == null || request.getEventType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El eventType ('ATENCIONES' o 'TELEMETRIA') es requerido");
        }

        String type = request.getEventType().trim().toUpperCase();
        Instant now = Instant.now();
        String traceId = "trc-" + UUID.randomUUID().toString().substring(0, 8);
        String customKey = request.getPartitionKey();

        if ("ATENCIONES".equals(type)) {
            String specialty = (request.getSpecialty() != null && !request.getSpecialty().isBlank())
                    ? request.getSpecialty().trim()
                    : "Cardiología";
            String status = (request.getStatus() != null && !request.getStatus().isBlank())
                    ? request.getStatus().trim()
                    : "CONFIRMED";
            int duration = request.getDurationMinutes() != null ? request.getDurationMinutes() : 30;

            AtencionMetricaEvent event = AtencionMetricaEvent.builder()
                    .eventId("evt-sim-" + UUID.randomUUID().toString().substring(0, 8))
                    .specialty(specialty)
                    .status(status)
                    .durationMinutes(duration)
                    .timestamp(now)
                    .traceId(traceId)
                    .build();

            if (customKey != null && !customKey.isBlank()) {
                atencionMetricaProducer.publishAtencionMetrica(event, customKey);
            } else {
                atencionMetricaProducer.publishAtencionMetrica(event);
            }

            return KafkaOperationResponse.builder()
                    .status("SUCCESS")
                    .message("Evento AtencionMetricaEvent publicado hacia " + properties.getTopics().getAtencionesStream())
                    .timestamp(now)
                    .details(Map.of(
                            "topic", properties.getTopics().getAtencionesStream(),
                            "partitionKey", (customKey != null && !customKey.isBlank()) ? customKey.trim() : specialty,
                            "event", event
                    ))
                    .build();

        } else if ("TELEMETRIA".equals(type)) {
            String component = (request.getSourceComponent() != null && !request.getSourceComponent().isBlank())
                    ? request.getSourceComponent().trim()
                    : "BFF-AppointmentService";
            String op = (request.getOperationType() != null && !request.getOperationType().isBlank())
                    ? request.getOperationType().trim()
                    : "QUERY_CATALOG";
            long latency = request.getExecutionTimeMs() != null ? request.getExecutionTimeMs() : (long)(50 + Math.random() * 250);
            int code = request.getStatusCode() != null ? request.getStatusCode() : 200;
            String severity = (request.getSeverity() != null && !request.getSeverity().isBlank())
                    ? request.getSeverity().trim().toUpperCase()
                    : "INFO";

            TelemetriaClinicaEvent event = TelemetriaClinicaEvent.builder()
                    .telemetryId("tel-sim-" + UUID.randomUUID().toString().substring(0, 8))
                    .sourceComponent(component)
                    .operationType(op)
                    .executionTimeMs(latency)
                    .statusCode(code)
                    .serverNode("node-bff-" + (1 + (int)(Math.random() * 3)))
                    .severity(severity)
                    .systemLoadPct(25.5 + Math.random() * 20.0)
                    .timestamp(now)
                    .traceId(traceId)
                    .details("Evento de telemetría de prueba generado para verificación de streaming en Kafka")
                    .build();

            if (customKey != null && !customKey.isBlank()) {
                telemetriaClinicaProducer.publishTelemetria(event, customKey);
            } else {
                telemetriaClinicaProducer.publishTelemetria(event);
            }

            return KafkaOperationResponse.builder()
                    .status("SUCCESS")
                    .message("Evento TelemetriaClinicaEvent publicado hacia " + properties.getTopics().getTelemetriaStream())
                    .timestamp(now)
                    .details(Map.of(
                            "topic", properties.getTopics().getTelemetriaStream(),
                            "partitionKey", (customKey != null && !customKey.isBlank()) ? customKey.trim() : component,
                            "event", event
                    ))
                    .build();
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de evento desconocido: '" + type + "'. Use 'ATENCIONES' o 'TELEMETRIA'");
        }
    }
}
