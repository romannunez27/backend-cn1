
package ms_pedidos_360.catalog.service;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;
import ms_pedidos_360.catalog.model.RevisionPrioridad;
import ms_pedidos_360.catalog.repository.RevisionPrioridadRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class RevisionPrioridadService {

    private final RevisionPrioridadRepository revisionRepository;

    public RevisionPrioridadService(
            RevisionPrioridadRepository revisionRepository) {
        this.revisionRepository = revisionRepository;
    }

    @Transactional
    public boolean procesarEvento(PrioridadNombreCambiadoEvent evento) {

        // Evitar procesar dos veces el mismo evento
        if (revisionRepository.existsByEventId(evento.eventId())) {
            return false;
        }

        // Normalizar ambos nombres para comparar
        String nombreAnteriorNormalizado =
                normalizarNombre(evento.nombreAnterior());

        String nombreNuevoNormalizado =
                normalizarNombre(evento.nombreNuevo());

        // Aplicar regla de negocio
        RevisionPrioridad.ResultadoRevision resultado;

        if (nombreAnteriorNormalizado.equals(nombreNuevoNormalizado)) {

            resultado = RevisionPrioridad.ResultadoRevision.CORRECCION_FORMATO;

        } else {

            resultado = RevisionPrioridad.ResultadoRevision.REQUIERE_REVISION;
        }

        // Construir registro de revisión
        RevisionPrioridad revision = new RevisionPrioridad();

        revision.setEventId(evento.eventId());
        revision.setPrioridadId(evento.prioridadId());
        revision.setNombreAnterior(evento.nombreAnterior());
        revision.setNombreNuevo(evento.nombreNuevo());
        revision.setResultado(resultado);
        revision.setFechaEvento(evento.fechaEvento());

        // Persistir resultado en PostgreSQL
        revisionRepository.save(revision);

        return true;
    }

    private String normalizarNombre(String nombre) {

        return nombre
                .toLowerCase(Locale.ROOT)
                .replaceAll("(?U)\\s+", "");
    }
}
