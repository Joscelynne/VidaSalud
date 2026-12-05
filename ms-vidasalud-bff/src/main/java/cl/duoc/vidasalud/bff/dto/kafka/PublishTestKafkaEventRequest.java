package cl.duoc.vidasalud.bff.dto.kafka;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublishTestKafkaEventRequest {

    @NotBlank(message = "El tipo de evento (eventType) es obligatorio: 'ATENCIONES' o 'TELEMETRIA'")
    private String eventType;

    private String partitionKey;

    private String specialty;
    private String status;

    @Min(value = 1, message = "durationMinutes debe ser mayor o igual a 1")
    private Integer durationMinutes;

    private String sourceComponent;
    private String operationType;

    @Min(value = 0, message = "executionTimeMs no puede ser negativo")
    private Long executionTimeMs;

    private Integer statusCode;
    private String severity;
}
