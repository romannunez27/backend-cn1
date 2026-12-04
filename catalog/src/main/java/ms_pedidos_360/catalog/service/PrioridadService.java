package ms_pedidos_360.catalog.service;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;
import ms_pedidos_360.catalog.exception.PrioridadDuplicadaException;
import ms_pedidos_360.catalog.exception.PrioridadNoEncontradaException;
import ms_pedidos_360.catalog.model.Prioridad;
import ms_pedidos_360.catalog.repository.PrioridadRepository;
import org.springframework.stereotype.Service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import java.util.List;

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

    public Prioridad crear(Prioridad prioridad) {

        if (prioridadRepository.existsByNombreIgnoreCase(prioridad.getNombre())) {
            throw new PrioridadDuplicadaException(
                    "Ya existe una prioridad con el nombre: " + prioridad.getNombre()
            );
        }

        prioridad.setId(null);
        prioridad.setActivo(true);

        return prioridadRepository.save(prioridad);
    }


    @Transactional
    public Prioridad actualizar(Long id, Prioridad datosPrioridad) {

        Prioridad prioridad = buscarPorId(id);

        // Guardar el nombre anterior
        String nombreAnterior = prioridad.getNombre();
        String nombreNuevo = datosPrioridad.getNombre();

        // Verificar que no exista otra prioridad con ese nombre
        var prioridadMismoNombre =
                prioridadRepository.findByNombreIgnoreCase(nombreNuevo);

        if (prioridadMismoNombre.isPresent()
                && !prioridadMismoNombre.get().getId().equals(id)) {

            throw new PrioridadDuplicadaException(
                    "Ya existe una prioridad con el nombre: "
                            + nombreNuevo
            );
        }

        // Actualizar los datos
        prioridad.setNombre(nombreNuevo);
        prioridad.setDescripcion(datosPrioridad.getDescripcion());

        if (datosPrioridad.getActivo() != null) {
            prioridad.setActivo(datosPrioridad.getActivo());
        }

        // Guardar primero en PostgreSQL
        Prioridad prioridadActualizada =
                prioridadRepository.save(prioridad);

        // Publicar evento solamente si cambió el nombre
        if (!Objects.equals(nombreAnterior, nombreNuevo)) {

            PrioridadNombreCambiadoEvent evento =
                    new PrioridadNombreCambiadoEvent(
                            UUID.randomUUID(),
                            Instant.now(),
                            id,
                            nombreAnterior,
                            nombreNuevo
                    );

            eventPublisher.publishEvent(evento);
        }

        return prioridadActualizada;
    }


    public void desactivar(Long id) {

        Prioridad prioridad = buscarPorId(id);

        prioridad.setActivo(false);

        prioridadRepository.save(prioridad);
    }
}