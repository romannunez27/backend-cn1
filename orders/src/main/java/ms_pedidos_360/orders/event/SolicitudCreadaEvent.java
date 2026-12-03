package ms_pedidos_360.orders.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record SolicitudCreadaEvent(

        @NotNull(message = "El eventId es obligatorio")
        UUID eventId,

        @NotNull(message = "La fecha del evento es obligatoria")
        Instant fechaEvento,

        @NotNull(message = "El ID de solicitud es obligatorio")
        @Positive(message = "El ID de solicitud debe ser mayor a 0")
        Long solicitudId,

        @NotNull(message = "El ID de prioridad es obligatorio")
        @Positive(message = "El ID de prioridad debe ser mayor a 0")
        Long prioridadId,

        @NotBlank(message = "El nombre de prioridad es obligatorio")
        @Size(max = 100, message = "La prioridad no puede superar los 100 caracteres")
        String prioridadNombre

) {
}
