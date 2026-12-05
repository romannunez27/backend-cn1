
package ms_pedidos_360.catalog.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "revision_prioridad")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RevisionPrioridad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(nullable = false)
    private Long prioridadId;

    @Column(nullable = false, length = 100)
    private String nombreAnterior;

    @Column(nullable = false, length = 100)
    private String nombreNuevo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ResultadoRevision resultado;

    @Column(nullable = false)
    private Instant fechaEvento;

    @Column(nullable = false, updatable = false)
    private Instant fechaProcesamiento;

    @PrePersist
    public void prePersist() {
        fechaProcesamiento = Instant.now();
    }

    public enum ResultadoRevision {
        CORRECCION_FORMATO,
        REQUIERE_REVISION
    }
}
