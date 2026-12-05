
package ms_pedidos_360.catalog.service;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;
import ms_pedidos_360.catalog.exception.PrioridadDuplicadaException;
import ms_pedidos_360.catalog.exception.PrioridadNoEncontradaException;
import ms_pedidos_360.catalog.model.Prioridad;
import ms_pedidos_360.catalog.repository.PrioridadRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class PrioridadService {

    private final PrioridadRepository prioridadRepository;
    private final ApplicationEventPublisher eventPublisher;

    public PrioridadService(
            PrioridadRepository prioridadRepository,
            ApplicationEventPublisher eventPublisher) {

        this.prioridadRepository = prioridadRepository;
        this.eventPublisher = eventPublisher;
    }

    // ============================================
    // LISTAR PRIORIDADES
    // ============================================

    public List<Prioridad> listarPrioridades() {
        return prioridadRepository.findByActivoTrue();
    }

    public List<Prioridad> listarTodas() {
        return prioridadRepository.findAll();
    }

    public Prioridad buscarPorId(Long id) {
        return prioridadRepository.findById(id)
                .orElseThrow(() ->
                        new PrioridadNoEncontradaException(
                                "Prioridad no encontrada con id: " + id
                        )
                );
    }

    // ============================================
    // CREAR PRIORIDAD - EP2
    // ============================================

    public Prioridad crear(Prioridad prioridad) {

        if (prioridadRepository.existsByNombreIgnoreCase(
                prioridad.getNombre())) {

            throw new PrioridadDuplicadaException(
                    "Ya existe una prioridad con el nombre: "
                            + prioridad.getNombre()
            );
        }

        prioridad.setId(null);
        prioridad.setActivo(true);

        return prioridadRepository.save(prioridad);
    }

    // ============================================
    // ACTUALIZAR PRIORIDAD - KAFKA EP3
    // ============================================

    @Transactional
    public Prioridad actualizar(Long id, Prioridad datosPrioridad) {

        Prioridad prioridad = buscarPorId(id);

        var prioridadMismoNombre =
                prioridadRepository.findByNombreIgnoreCase(
                        datosPrioridad.getNombre()
                );

        if (prioridadMismoNombre.isPresent()
                && !prioridadMismoNombre.get().getId().equals(id)) {

            throw new PrioridadDuplicadaException(
                    "Ya existe una prioridad con el nombre: "
                            + datosPrioridad.getNombre()
            );
        }

        // EP3: Conservar nombre anterior
        String nombreAnterior = prioridad.getNombre();

        prioridad.setNombre(datosPrioridad.getNombre());
        prioridad.setDescripcion(datosPrioridad.getDescripcion());

        if (datosPrioridad.getActivo() != null) {
            prioridad.setActivo(datosPrioridad.getActivo());
        }

        // Persistir cambios en RDS
        Prioridad guardada = prioridadRepository.save(prioridad);

        // EP3: Generar evento solamente si cambio el nombre
        if (!nombreAnterior.equals(guardada.getNombre())) {

            PrioridadNombreCambiadoEvent evento =
                    new PrioridadNombreCambiadoEvent(
                            UUID.randomUUID(),
                            Instant.now(),
                            guardada.getId(),
                            nombreAnterior,
                            guardada.getNombre()
                    );

            // Kafka publicara el evento despues del commit
            eventPublisher.publishEvent(evento);
        }

        return guardada;
    }

    // ============================================
    // DESACTIVAR PRIORIDAD - EP2
    // ============================================

    public void desactivar(Long id) {

        Prioridad prioridad = buscarPorId(id);

        prioridad.setActivo(false);

        prioridadRepository.save(prioridad);
    }
}
