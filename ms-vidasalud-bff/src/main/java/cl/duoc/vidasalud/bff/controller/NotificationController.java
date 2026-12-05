package cl.duoc.vidasalud.bff.controller;

import cl.duoc.vidasalud.bff.dto.NotificationDto;
import cl.duoc.vidasalud.bff.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Controlador REST para consultar y gestionar notificaciones de negocio en VidaSalud.
 * Los eventos son originados por RabbitMQ (topic vidasalud.notificacion.#)
 * y persistidos por el consumidor NotificationAuditConsumer.
 */
@Slf4j
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('Admin', 'Recepcionista', 'Paciente', 'Auditor')")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ResponseEntity<List<NotificationDto>> getNotifications(
            Authentication authentication,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {

        if (isStaffOrAdmin(authentication)) {
            return ResponseEntity.ok(notificationService.findAll(limit, offset));
        }

        String owner = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(notificationService.findByOwner(owner, limit, offset));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Map<String, Object>> markAsRead(@PathVariable String id,
                                                          Authentication authentication) {
        boolean updated;
        if (isStaffOrAdmin(authentication)) {
            updated = notificationService.markAsRead(id);
        } else {
            String owner = authentication != null ? authentication.getName() : null;
            updated = notificationService.markAsReadForOwner(id, owner);
            if (!updated) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No se encontró una notificación propia con ID " + id);
            }
        }
        return ResponseEntity.ok(Map.of("id", id, "read", updated));
    }

    @PostMapping("/mark-all-read")
    public ResponseEntity<Map<String, Object>> markAllAsRead(Authentication authentication) {
        int count = isStaffOrAdmin(authentication)
                ? notificationService.markAllAsRead()
                : notificationService.markAllAsReadForOwner(authentication != null ? authentication.getName() : null);
        return ResponseEntity.ok(Map.of("markedCount", count));
    }

    private boolean isStaffOrAdmin(Authentication authentication) {
        if (authentication == null) return false;
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_Admin") || a.equals("ROLE_Recepcionista") || a.equals("ROLE_Auditor"));
    }
}
