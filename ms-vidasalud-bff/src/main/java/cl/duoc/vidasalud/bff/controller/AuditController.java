package cl.duoc.vidasalud.bff.controller;

import cl.duoc.vidasalud.bff.dto.AuditDto;
import cl.duoc.vidasalud.bff.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    @GetMapping("/logs")
    @PreAuthorize("hasAnyRole('Admin', 'Auditor')")
    public ResponseEntity<List<AuditDto>> getAuditLogs() {
        return ResponseEntity.ok(auditService.findRecent());
    }
}
