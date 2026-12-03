package ms_pedidos_360.orders.repository;

import ms_pedidos_360.orders.model.AtencionSolicitud;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AtencionSolicitudRepository
        extends JpaRepository<AtencionSolicitud, Long> {

    boolean existsByEventId(UUID eventId);
}
