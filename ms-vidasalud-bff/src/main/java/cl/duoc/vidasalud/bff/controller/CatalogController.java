package cl.duoc.vidasalud.bff.controller;

import cl.duoc.vidasalud.bff.dto.CatalogDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/catalog")
@RequiredArgsConstructor
public class CatalogController {

    private final JdbcTemplate jdbcTemplate;

    @GetMapping("/specialties")
    @PreAuthorize("hasAnyRole('Admin', 'Recepcionista', 'Paciente')")
    public ResponseEntity<List<CatalogDto>> getSpecialties() {
        List<CatalogDto> specialties = jdbcTemplate.query("""
                SELECT id, name, description, available_doctors_count, consultation_fee, active
                FROM vidasalud_specialties
                ORDER BY id
                """, (rs, rowNum) -> CatalogDto.builder()
                .id(rs.getString("id"))
                .name(rs.getString("name"))
                .description(rs.getString("description"))
                .availableDoctorsCount(rs.getInt("available_doctors_count"))
                .consultationFee(rs.getDouble("consultation_fee"))
                .active(rs.getBoolean("active"))
                .build());
        return ResponseEntity.ok(specialties);
    }

    @PostMapping("/specialties")
    @PreAuthorize("hasRole('Admin')")
    public ResponseEntity<CatalogDto> createSpecialty(@Valid @RequestBody CreateSpecialtyRequest request) {
        String id = "SPEC-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        String desc = (request.description() != null && !request.description().isBlank())
                ? request.description().trim()
                : "Especialidad médica clínica";
        jdbcTemplate.update("""
                INSERT INTO vidasalud_specialties (id, name, description, available_doctors_count, consultation_fee, active)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                id,
                request.name().trim(),
                desc,
                request.availableDoctorsCount(),
                request.consultationFee(),
                request.active());

        return ResponseEntity.status(HttpStatus.CREATED).body(CatalogDto.builder()
                .id(id)
                .name(request.name().trim())
                .description(desc)
                .availableDoctorsCount(request.availableDoctorsCount())
                .consultationFee(request.consultationFee())
                .active(request.active())
                .build());
    }

    public record CreateSpecialtyRequest(
            @NotBlank(message = "El nombre de la especialidad es obligatorio") String name,
            String description,
            @Min(value = 1, message = "Debe haber al menos 1 médico") int availableDoctorsCount,
            @Min(value = 0, message = "El arancel debe ser positivo") double consultationFee,
            boolean active
    ) { }
}
