package cl.duoc.vidasalud.bff.filter;

import cl.duoc.vidasalud.bff.event.TelemetriaClinicaEvent;
import cl.duoc.vidasalud.bff.producer.TelemetriaClinicaProducer;
import cl.duoc.vidasalud.bff.service.AuditService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String VERIFIED_USER_ATTR = "VIDASALUD_VERIFIED_USER";

    private final ObjectProvider<TelemetriaClinicaProducer> telemetryProducerProvider;
    private final ObjectProvider<AuditService> auditServiceProvider;

    public RequestLoggingFilter(ObjectProvider<TelemetriaClinicaProducer> telemetryProducerProvider,
                                ObjectProvider<AuditService> auditServiceProvider) {
        this.telemetryProducerProvider = telemetryProducerProvider;
        this.auditServiceProvider = auditServiceProvider;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        long startTime = System.currentTimeMillis();
        String traceId = request.getHeader(TRACE_ID_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = "tr-" + UUID.randomUUID().toString().substring(0, 8);
        }

        response.setHeader(TRACE_ID_HEADER, traceId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - startTime;
            int status = response.getStatus();
            String uri = request.getRequestURI() != null ? request.getRequestURI() : "/";
            String method = request.getMethod();

            String username = resolveUsername(request);

            log.info("[BFF AUDIT LOG] TraceId={} | Timestamp={} | User={} | Method={} | Endpoint={} | Status={} | Duration={}ms",
                    traceId,
                    Instant.now(),
                    username,
                    method,
                    uri,
                    status,
                    duration
            );

            if (uri.startsWith("/api/") && !"OPTIONS".equalsIgnoreCase(method)) {
                publishTelemetry(uri, method, status, duration, traceId, username);
                persistAuditIfRelevant(uri, method, status, duration, traceId, username, request.getRemoteAddr());
            }
        }
    }

    private String resolveUsername(HttpServletRequest request) {
        Object attr = request.getAttribute(VERIFIED_USER_ATTR);
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return (auth != null && auth.isAuthenticated()) ? auth.getName() : "ANONYMOUS";
    }

    private void publishTelemetry(String uri, String method, int status, long duration, String traceId, String username) {
        TelemetriaClinicaProducer producer = telemetryProducerProvider.getIfAvailable();
        if (producer == null) return;
        try {
            String severity = status >= 500 ? "CRITICAL" : (duration > 2000L || status >= 400 ? "WARN" : "INFO");
            producer.publishTelemetria(TelemetriaClinicaEvent.builder()
                    .telemetryId("tel-api-" + UUID.randomUUID().toString().substring(0, 8))
                    .sourceComponent("vidasalud-bff")
                    .operationType(method + " " + uri)
                    .executionTimeMs(duration)
                    .statusCode(status)
                    .severity(severity)
                    .timestamp(Instant.now())
                    .traceId(traceId)
                    .details("User=" + username)
                    .build());
        } catch (Exception ex) {
            log.debug("[KAFKA-TELEMETRY] Error no bloqueante emitiendo telemetría HTTP: {}", ex.getMessage());
        }
    }

    private void persistAuditIfRelevant(String uri, String method, int status, long duration,
                                        String traceId, String username, String remoteAddr) {
        if (uri.startsWith("/api/audit") || uri.startsWith("/api/notifications")) {
            return;
        }
        boolean isFailure = status >= 400;
        boolean isMe = "/api/me".equals(uri) && status < 400;
        if (!isFailure && !isMe) {
            return;
        }
        AuditService auditService = auditServiceProvider.getIfAvailable();
        if (auditService == null) return;
        String auditStatus = (status == 401 || status == 403) ? "UNAUTHORIZED" : (status >= 400 ? "ERROR" : "SUCCESS");
        auditService.recordEvent(
                username,
                method + " " + uri,
                "BFF-Security",
                auditStatus,
                remoteAddr,
                traceId,
                "HTTP " + status + " en " + duration + "ms"
        );
    }
}
