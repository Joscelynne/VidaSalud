package cl.duoc.vidasalud.bff.controller;

import cl.duoc.vidasalud.bff.dto.AppointmentDto;
import cl.duoc.vidasalud.bff.dto.CreateAppointmentRequest;
import cl.duoc.vidasalud.bff.event.AppointmentConfirmedEvent;
import cl.duoc.vidasalud.bff.event.AppointmentCreatedEvent;
import cl.duoc.vidasalud.bff.event.AtencionMetricaEvent;
import cl.duoc.vidasalud.bff.event.NotificationAuditEvent;
import cl.duoc.vidasalud.bff.producer.AppointmentEventProducer;
import cl.duoc.vidasalud.bff.producer.AtencionMetricaProducer;
import cl.duoc.vidasalud.bff.producer.AuditEventProducer;
import cl.duoc.vidasalud.bff.service.AppointmentService;
import cl.duoc.vidasalud.bff.service.AuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private static final int DEFAULT_DURATION_MINUTES = 30;

    private final AppointmentEventProducer appointmentEventProducer;
    private final AuditEventProducer auditEventProducer;
    private final AppointmentService appointmentService;
    private final AtencionMetricaProducer atencionMetricaProducer;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasAnyRole('Admin', 'Recepcionista', 'Paciente')")
    public ResponseEntity<List<AppointmentDto>> getAllAppointments(Authentication authentication) {
        if (isPatientOnly(authentication)) {
            return ResponseEntity.ok(appointmentService.findByOwner(authentication.getName()));
        }
        return ResponseEntity.ok(appointmentService.findAll());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('Admin', 'Recepcionista', 'Paciente')")
    public ResponseEntity<AppointmentDto> getAppointmentById(@PathVariable String id, Authentication authentication) {
        AppointmentDto dto = appointmentService.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la atención " + id));

        if (isPatientOnly(authentication)) {
            String owner = dto.getPatientSub();
            if (owner == null || !owner.equalsIgnoreCase(authentication.getName())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "No tiene permisos para consultar la atención " + id);
            }
        }
        return ResponseEntity.ok(dto);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('Admin', 'Recepcionista', 'Paciente')")
    public ResponseEntity<AppointmentDto> createAppointment(@Valid @RequestBody CreateAppointmentRequest request,
                                                            Authentication authentication) {
        boolean patientOnly = isPatientOnly(authentication);
        String creator = authentication != null ? authentication.getName() : request.getPatientName();
        AppointmentDto dto = appointmentService.create(request, creator, patientOnly);
        String traceId = UUID.randomUUID().toString().substring(0, 8);
        int durationMinutes = request.getDurationMinutes() != null ? request.getDurationMinutes() : DEFAULT_DURATION_MINUTES;

        // 1. Publicar evento de agendamiento en RabbitMQ (Direct Exchange -> citas.crear)
        try {
            appointmentEventProducer.publishAppointmentCreated(
                    AppointmentCreatedEvent.builder()
                            .appointmentId(dto.getId())
                            .patientIdentifier(dto.getPatientSub() != null ? dto.getPatientSub() : dto.getPatientName())
                            .patientName(dto.getPatientName())
                            .doctorName(dto.getDoctorName())
                            .specialty(dto.getSpecialty())
                            .dateTime(dto.getDateTime())
                            .roomNumber(dto.getRoomNumber())
                            .notes(dto.getNotes())
                            .status(dto.getStatus())
                            .build()
            );
        } catch (Exception ex) {
            log.error("Fallo al publicar AppointmentCreatedEvent para la cita {}. Revirtiendo persistencia.", dto.getId(), ex);
            appointmentService.delete(dto.getId());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo agendar la cita debido a un fallo en el broker de mensajería RabbitMQ", ex);
        }

        // 2. Publicar evento de notificación en RabbitMQ (Topic Exchange -> vidasalud.notificacion.#)
        try {
            auditEventProducer.publishNotificationAudit(
                    "vidasalud.notificacion.cita.creada",
                    NotificationAuditEvent.builder()
                            .eventId("evt-notif-" + UUID.randomUUID().toString().substring(0, 8))
                            .action("APPOINTMENT_CREATED")
                            .resource("AppointmentController")
                            .user(dto.getPatientName())
                            .patientSub(dto.getPatientSub())
                            .appointmentId(dto.getId())
                            .status("SUCCESS")
                            .traceId(traceId)
                            .details(String.format("Nueva cita %s agendada para %s en %s con %s para %s",
                                    dto.getId(), dto.getPatientName(), dto.getSpecialty(), dto.getDoctorName(), dto.getDateTime()))
                            .build()
            );
        } catch (Exception ex) {
            log.warn("No se pudo emitir evento de notificación para cita {}: {}", dto.getId(), ex.getMessage());
        }

        // 3. Publicar evento de streaming analítico en Apache Kafka (Tópico -> vidasalud.atenciones.stream)
        try {
            atencionMetricaProducer.publishAtencionMetrica(
                    AtencionMetricaEvent.builder()
                            .eventId("evt-stream-" + UUID.randomUUID().toString().substring(0, 8))
                            .specialty(dto.getSpecialty())
                            .status(dto.getStatus())
                            .durationMinutes(durationMinutes)
                            .timestamp(Instant.now())
                            .traceId(traceId)
                            .build()
            );
        } catch (Exception ex) {
            log.warn("[KAFKA] No se pudo emitir evento de analítica Kafka para cita {}: {}", dto.getId(), ex.getMessage());
        }

        auditService.recordEvent(creator, "POST /api/appointments", "AppointmentController", "SUCCESS",
                null, traceId, "Cita " + dto.getId() + " agendada en " + dto.getSpecialty());

        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('Admin', 'Recepcionista')")
    public ResponseEntity<AppointmentDto> confirmAppointment(@PathVariable String id,
                                                             Authentication authentication) {
        AppointmentService.ConfirmationResult result = appointmentService.confirm(id);
        AppointmentDto dto = result.appointment();
        if (result.newlyConfirmed()) {
            String actor = authentication != null ? authentication.getName() : "BFF-Controller";
            String traceId = UUID.randomUUID().toString().substring(0, 8);
            try {
                appointmentEventProducer.publishAppointmentConfirmed(
                        AppointmentConfirmedEvent.builder()
                                .appointmentId(dto.getId())
                                .confirmedBy(actor)
                                .dateTime(dto.getDateTime())
                                .status(dto.getStatus())
                                .notes("Confirmación emitida desde endpoint REST /api/appointments/" + dto.getId() + "/confirm")
                                .build()
                );
            } catch (Exception ex) {
                log.error("Fallo al publicar AppointmentConfirmedEvent para {}. Revirtiendo a PENDING.", dto.getId(), ex);
                appointmentService.revertToPending(dto.getId());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "La atención no pudo ser confirmada debido a una falla en el broker RabbitMQ", ex);
            }

            try {
                auditEventProducer.publishNotificationAudit(
                        "vidasalud.notificacion.cita.confirmada",
                        NotificationAuditEvent.builder()
                                .eventId("evt-notif-" + UUID.randomUUID().toString().substring(0, 8))
                                .action("APPOINTMENT_CONFIRMED")
                                .resource("AppointmentController")
                                .user(dto.getPatientName())
                                .patientSub(dto.getPatientSub())
                                .appointmentId(dto.getId())
                                .status("SUCCESS")
                                .traceId(traceId)
                                .details(String.format("Cita médica %s confirmada para paciente %s con %s",
                                        dto.getId(), dto.getPatientName(), dto.getDoctorName()))
                                .build()
                );
            } catch (Exception ex) {
                log.warn("No se pudo emitir notificación de confirmación para cita {}: {}", dto.getId(), ex.getMessage());
            }

            try {
                atencionMetricaProducer.publishAtencionMetrica(
                        AtencionMetricaEvent.builder()
                                .eventId("evt-stream-" + UUID.randomUUID().toString().substring(0, 8))
                                .specialty(dto.getSpecialty())
                                .status("CONFIRMED")
                                .durationMinutes(DEFAULT_DURATION_MINUTES)
                                .timestamp(Instant.now())
                                .traceId(traceId)
                                .build()
                );
            } catch (Exception ex) {
                log.warn("[KAFKA] No se pudo emitir evento de confirmación Kafka para cita {}: {}", dto.getId(), ex.getMessage());
            }

            auditService.recordEvent(actor, "POST /api/appointments/" + dto.getId() + "/confirm",
                    "AppointmentController", "SUCCESS", null, traceId,
                    "Estado actualizado a CONFIRMED para " + dto.getPatientName());
        }
        return ResponseEntity.ok(dto);
    }

    private boolean isPatientOnly(Authentication authentication) {
        if (authentication == null) return false;
        boolean hasStaff = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_Admin") || a.equals("ROLE_Recepcionista"));
        return !hasStaff;
    }
}
