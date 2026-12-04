package ms_pedidos_360.catalog.repository;

import ms_pedidos_360.catalog.model.RevisionPrioridad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RevisionPrioridadRepository
        extends JpaRepository<RevisionPrioridad, Long> {

    // Verificar si un evento Kafka ya fue procesado
    boolean existsByEventId(UUID eventId);

}
