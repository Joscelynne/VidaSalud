package cl.duoc.vidasalud.bff.service;

import cl.duoc.vidasalud.bff.dto.amqp.DlqEventDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Registra en base de datos y logs los mensajes rechazados hacia colas Dead Letter (DLQ).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DlqAuditService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    public void recordDeadLetter(String queueName, String dlqName, String routingKey,
                                 String eventId, Object payload, String reason) {
        String id = "DLQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String jsonPayload = serializeSafely(payload);
        String safeReason = (reason != null && !reason.isBlank()) ? reason : "Mensaje derivado a DLQ";

        log.error("[DLQ-AUDIT] Registrando mensaje no procesado id=[{}] queue=[{}] dlq=[{}] eventId=[{}] motivo=[{}]",
                id, queueName, dlqName, eventId, safeReason);

        try {
            jdbcTemplate.update("""
                    INSERT INTO vidasalud_dlq_events
                        (id, queue_name, dlq_name, routing_key, event_id, payload, reason)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, queueName, dlqName, routingKey, eventId, jsonPayload, safeReason);
        } catch (Exception ex) {
            log.error("[DLQ-AUDIT] No se pudo persistir registro DLQ [{}] en BD: {}", id, ex.getMessage());
        }
    }

    public List<DlqEventDto> findRecent() {
        return jdbcTemplate.query("""
                SELECT id, queue_name, dlq_name, routing_key, event_id, payload, reason, created_at
                FROM vidasalud_dlq_events
                ORDER BY created_at DESC
                LIMIT 50
                """, (rs, rowNum) -> DlqEventDto.builder()
                .id(rs.getString("id"))
                .queueName(rs.getString("queue_name"))
                .dlqName(rs.getString("dlq_name"))
                .routingKey(rs.getString("routing_key"))
                .eventId(rs.getString("event_id"))
                .payload(rs.getString("payload"))
                .reason(rs.getString("reason"))
                .createdAt(rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant().toString() : null)
                .build());
    }

    private String serializeSafely(Object payload) {
        if (payload == null) return "{}";
        try {
            String raw = objectMapper.writeValueAsString(payload);
            return raw.length() > 3500 ? raw.substring(0, 3500) : raw;
        } catch (Exception ex) {
            return String.valueOf(payload);
        }
    }
}
