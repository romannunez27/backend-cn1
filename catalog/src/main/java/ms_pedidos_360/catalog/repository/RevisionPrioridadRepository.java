package ms_pedidos_360.catalog.repository;

import ms_pedidos_360.catalog.model.RevisionPrioridad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface RevisionPrioridadRepository
        extends JpaRepository<RevisionPrioridad, Long> {

    boolean existsByEventId(UUID eventId);
}
