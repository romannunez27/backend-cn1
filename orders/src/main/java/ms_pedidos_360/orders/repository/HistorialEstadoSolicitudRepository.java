package ms_pedidos_360.orders.repository;

import ms_pedidos_360.orders.model.HistorialEstadoSolicitud;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface HistorialEstadoSolicitudRepository
        extends JpaRepository<HistorialEstadoSolicitud, Long> {

    boolean existsByEventId(UUID eventId);
}
