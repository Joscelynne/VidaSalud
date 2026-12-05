package cl.duoc.vidasalud.bff.dto.amqp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DlqEventDto {
    private String id;
    private String queueName;
    private String dlqName;
    private String routingKey;
    private String eventId;
    private String payload;
    private String reason;
    private String createdAt;
}
