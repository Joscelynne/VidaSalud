package cl.duoc.vidasalud.bff.service;

import cl.duoc.vidasalud.bff.dto.AuditDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final JdbcTemplate jdbcTemplate;

    public void recordEvent(String username, String action, String resource,
                            String status, String ipAddress, String traceId, String details) {
        String id = "LOG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        try {
            jdbcTemplate.update("""
                    INSERT INTO vidasalud_audit_logs
                        (id, username, action, resource, status, ip_address, trace_id, details)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id,
                    truncate(username, 200, "ANONYMOUS"),
                    truncate(action, 255, "UNKNOWN"),
                    truncate(resource, 150, "BFF"),
                    truncate(status, 40, "INFO"),
                    truncate(ipAddress, 80, "0.0.0.0"),
                    truncate(traceId, 80, ""),
                    details != null ? details : "");
        } catch (Exception ex) {
            log.debug("No se pudo persistir audit log [{}]: {}", action, ex.getMessage());
        }
    }

    public List<AuditDto> findRecent() {
        return jdbcTemplate.query("""
                SELECT id, event_time, username, action, resource, status, ip_address, trace_id, details
                FROM vidasalud_audit_logs
                ORDER BY event_time DESC
                LIMIT 100
                """, (rs, rowNum) -> AuditDto.builder()
                .id(rs.getString("id"))
                .timestamp(rs.getTimestamp("event_time") != null ? rs.getTimestamp("event_time").toInstant().toString() : null)
                .user(rs.getString("username"))
                .action(rs.getString("action"))
                .resource(rs.getString("resource"))
                .status(rs.getString("status"))
                .ipAddress(rs.getString("ip_address"))
                .traceId(rs.getString("trace_id"))
                .details(rs.getString("details"))
                .build());
    }

    private String truncate(String value, int maxLen, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
