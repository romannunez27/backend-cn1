
package ms_pedidos_360.catalog.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record PrioridadNombreCambiadoEvent(

        @NotNull(message = "El eventId es obligatorio")
        UUID eventId,

        @NotNull(message = "La fecha del evento es obligatoria")
        Instant fechaEvento,

        @NotNull(message = "El ID de prioridad es obligatorio")
        @Positive(message = "El ID de prioridad debe ser mayor a 0")
        Long prioridadId,

        @NotBlank(message = "El nombre anterior es obligatorio")
        @Size(max = 100, message = "El nombre anterior no puede superar los 100 caracteres")
        String nombreAnterior,

        @NotBlank(message = "El nombre nuevo es obligatorio")
        @Size(max = 100, message = "El nombre nuevo no puede superar los 100 caracteres")
        String nombreNuevo

) {
}
