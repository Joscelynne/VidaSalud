package cl.duoc.vidasalud.bff.controller;

import cl.duoc.vidasalud.bff.consumer.AtencionMetricaConsumer;
import cl.duoc.vidasalud.bff.consumer.TelemetriaClinicaConsumer;
import cl.duoc.vidasalud.bff.dto.ReportDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/report")
@RequiredArgsConstructor
public class ReportController {

    private final JdbcTemplate jdbcTemplate;
    private final AtencionMetricaConsumer atencionMetricaConsumer;
    private final TelemetriaClinicaConsumer telemetriaClinicaConsumer;

    @GetMapping("/kpis")
    @PreAuthorize("hasRole('Admin')")
    public ResponseEntity<ReportDto> getKPIs() {
        long total = queryCount("SELECT COUNT(*) FROM vidasalud_appointments");
        long completedOrConfirmed = queryCount("SELECT COUNT(*) FROM vidasalud_appointments WHERE status IN ('COMPLETED', 'CONFIRMED')");
        long pending = queryCount("SELECT COUNT(*) FROM vidasalud_appointments WHERE status IN ('PENDING', 'IN_PROGRESS')");
        long cancelled = queryCount("SELECT COUNT(*) FROM vidasalud_appointments WHERE status = 'CANCELLED'");

        Double revenue = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(COALESCE(s.consultation_fee, 30000)), 0)
                FROM vidasalud_appointments a
                LEFT JOIN vidasalud_specialties s ON LOWER(a.specialty) = LOWER(s.name)
                WHERE a.status <> 'CANCELLED'
                """, Double.class);

        double completionRate = total > 0
                ? Math.round(((completedOrConfirmed * 100.0) / total) * 10.0) / 10.0
                : 100.0;

        ReportDto report = ReportDto.builder()
                .totalAppointments(total)
                .completedAppointments(completedOrConfirmed)
                .pendingAppointments(pending)
                .cancelledAppointments(cancelled)
                .monthlyRevenue(revenue != null ? revenue : 0.0)
                .patientSatisfactionRate(completionRate)
                .build();
        return ResponseEntity.ok(report);
    }

    @GetMapping("/specialties")
    @PreAuthorize("hasAnyRole('Admin', 'Auditor')")
    public ResponseEntity<List<Map<String, Object>>> getSpecialtyReport() {
        long totalAll = queryCount("SELECT COUNT(*) FROM vidasalud_appointments");
        List<Map<String, Object>> breakdown = jdbcTemplate.query("""
                SELECT a.specialty,
                       COUNT(*) AS total
                FROM vidasalud_appointments a
                GROUP BY a.specialty
                ORDER BY total DESC
                """, (rs, rowNum) -> {
            long count = rs.getLong("total");
            double pct = totalAll > 0 ? Math.round(((count * 100.0) / totalAll) * 10.0) / 10.0 : 0.0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("specialtyName", rs.getString("specialty"));
            row.put("count", count);
            row.put("percentage", pct);
            return row;
        });
        return ResponseEntity.ok(breakdown);
    }

    @GetMapping("/streaming-metrics")
    @PreAuthorize("hasAnyRole('Admin', 'Auditor')")
    public ResponseEntity<Map<String, Object>> getStreamingMetrics() {
        Map<String, Long> specialtyCounts = new LinkedHashMap<>();
        atencionMetricaConsumer.getSpecialtyCounts().forEach((k, v) -> specialtyCounts.put(k, v.get()));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("kafkaAnalyticsProcessed", atencionMetricaConsumer.getTotalEventsProcessed().get());
        metrics.put("kafkaTelemetryProcessed", telemetriaClinicaConsumer.getTotalTelemetryProcessed().get());
        metrics.put("kafkaAlertsTriggered", telemetriaClinicaConsumer.getAlertsTriggered().get());
        metrics.put("specialtyCounts", specialtyCounts);
        return ResponseEntity.ok(metrics);
    }

    private long queryCount(String sql) {
        Long val = jdbcTemplate.queryForObject(sql, Long.class);
        return val != null ? val : 0L;
    }
}
