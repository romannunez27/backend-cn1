
package ms_pedidos_360.orders.event;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ms_pedidos_360.orders.model.EstadoSolicitud;

import java.time.Instant;
import java.util.UUID;

public record SolicitudEstadoCambiadoEvent(

        @NotNull(message = "El eventId es obligatorio")
        UUID eventId,

        @NotNull(message = "La fecha del evento es obligatoria")
        Instant fechaEvento,

        @NotNull(message = "El ID de solicitud es obligatorio")
        @Positive(message = "El ID de solicitud debe ser mayor a 0")
        Long solicitudId,

        @NotNull(message = "El estado anterior es obligatorio")
        EstadoSolicitud estadoAnterior,

        @NotNull(message = "El estado nuevo es obligatorio")
        EstadoSolicitud estadoNuevo

) {
}
