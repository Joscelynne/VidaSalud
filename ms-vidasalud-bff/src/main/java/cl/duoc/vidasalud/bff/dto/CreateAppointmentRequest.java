package cl.duoc.vidasalud.bff.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Solicitud de creación / agendamiento de una nueva atención médica en VidaSalud.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateAppointmentRequest {

    @Size(max = 100, message = "El ID no puede superar 100 caracteres")
    private String id;

    @NotBlank(message = "El nombre del paciente es obligatorio")
    @Size(max = 200, message = "El nombre del paciente no puede superar 200 caracteres")
    private String patientName;

    @NotBlank(message = "El nombre del médico es obligatorio")
    @Size(max = 200, message = "El nombre del médico no puede superar 200 caracteres")
    private String doctorName;

    @NotBlank(message = "La especialidad es obligatoria")
    @Size(max = 120, message = "La especialidad no puede superar 120 caracteres")
    private String specialty;

    @NotBlank(message = "La fecha y hora son obligatorias")
    @Size(max = 40, message = "La fecha y hora no puede superar 40 caracteres")
    private String dateTime;

    @Size(max = 80, message = "El número de box no puede superar 80 caracteres")
    private String roomNumber;

    @Size(max = 2000, message = "Las notas no pueden superar 2000 caracteres")
    private String notes;

    @Pattern(regexp = "^(PENDING|CONFIRMED|IN_PROGRESS|COMPLETED|CANCELLED)$",
            message = "Estado de cita inválido")
    @Builder.Default
    private String status = "PENDING";

    @Min(value = 5, message = "La duración mínima es 5 minutos")
    private Integer durationMinutes;
}
