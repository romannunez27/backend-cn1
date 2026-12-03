
package ms_pedidos_360.orders.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "historial_estado_solicitud")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HistorialEstadoSolicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(nullable = false)
    private Long solicitudId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoSolicitud estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoSolicitud estadoNuevo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ResultadoSeguimiento resultado;

    @Column(nullable = false)
    private Instant fechaEvento;

    @Column(nullable = false, updatable = false)
    private Instant fechaProcesamiento;

    @PrePersist
    public void prePersist() {
        fechaProcesamiento = Instant.now();
    }

    public enum ResultadoSeguimiento {
        CONTINUA_EN_SEGUIMIENTO,
        SALE_DE_ATENCION
    }
}
