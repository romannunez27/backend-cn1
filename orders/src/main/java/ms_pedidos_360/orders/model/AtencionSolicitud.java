
package ms_pedidos_360.orders.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "atencion_solicitud")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AtencionSolicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(nullable = false)
    private Long solicitudId;

    @Column(nullable = false)
    private Long prioridadId;

    @Column(nullable = false, length = 100)
    private String prioridadNombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoAtencion resultado;

    @Column(nullable = false)
    private Instant fechaEvento;

    @Column(nullable = false, updatable = false)
    private Instant fechaProcesamiento;

    @PrePersist
    public void prePersist() {
        fechaProcesamiento = Instant.now();
    }

    public enum TipoAtencion {
        ATENCION_PREFERENTE,
        ATENCION_NORMAL
    }
}
