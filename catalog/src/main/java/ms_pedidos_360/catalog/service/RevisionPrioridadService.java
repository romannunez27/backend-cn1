package ms_pedidos_360.catalog.service;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;
import ms_pedidos_360.catalog.model.RevisionPrioridad;
import ms_pedidos_360.catalog.repository.RevisionPrioridadRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class RevisionPrioridadService {

    private final RevisionPrioridadRepository revisionRepository;

    public RevisionPrioridadService(
            RevisionPrioridadRepository revisionRepository) {

        this.revisionRepository = revisionRepository;
    }

    @Transactional
    public Optional<RevisionPrioridad.ResultadoRevision> procesarCambioNombre(
            PrioridadNombreCambiadoEvent evento) {

        // Comprobar que realmente exista un cambio
        if (evento.nombreAnterior().equals(evento.nombreNuevo())) {
            throw new IllegalArgumentException(
                    "nombreNuevo: debe ser diferente al nombre anterior"
            );
        }

        // Evitar procesar dos veces el mismo evento
        if (revisionRepository.existsByEventId(evento.eventId())) {
            return Optional.empty();
        }

        // Normalizar los nombres
        String anterior = normalizar(evento.nombreAnterior());
        String nuevo = normalizar(evento.nombreNuevo());

        // Aplicar regla de negocio
        RevisionPrioridad.ResultadoRevision resultado;

        if (anterior.equals(nuevo)) {

            resultado = RevisionPrioridad
                    .ResultadoRevision.CORRECCION_FORMATO;

        } else {

            resultado = RevisionPrioridad
                    .ResultadoRevision.REQUIERE_REVISION;
        }

        // Construir registro
        RevisionPrioridad revision = new RevisionPrioridad();

        revision.setEventId(evento.eventId());
        revision.setPrioridadId(evento.prioridadId());
        revision.setNombreAnterior(evento.nombreAnterior());
        revision.setNombreNuevo(evento.nombreNuevo());
        revision.setFechaEvento(evento.fechaEvento());
        revision.setResultado(resultado);

        // Persistir resultado
        revisionRepository.save(revision);

        return Optional.of(resultado);
    }

    private String normalizar(String nombre) {

        return nombre
                .replaceAll("(?U)\\s+", "")
                .toLowerCase(Locale.ROOT);
    }
}
