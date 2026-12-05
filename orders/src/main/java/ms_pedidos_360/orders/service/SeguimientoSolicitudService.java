package ms_pedidos_360.orders.service;

import ms_pedidos_360.orders.event.SolicitudCreadaEvent;
import ms_pedidos_360.orders.event.SolicitudEstadoCambiadoEvent;
import ms_pedidos_360.orders.model.AtencionSolicitud;
import ms_pedidos_360.orders.model.HistorialEstadoSolicitud;
import ms_pedidos_360.orders.model.EstadoSolicitud;
import ms_pedidos_360.orders.repository.AtencionSolicitudRepository;
import ms_pedidos_360.orders.repository.HistorialEstadoSolicitudRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class SeguimientoSolicitudService {

    private final AtencionSolicitudRepository atencionRepository;
    private final HistorialEstadoSolicitudRepository historialRepository;

    public SeguimientoSolicitudService(
            AtencionSolicitudRepository atencionRepository,
            HistorialEstadoSolicitudRepository historialRepository) {

        this.atencionRepository = atencionRepository;
        this.historialRepository = historialRepository;
    }

    // ============================================
    // REGLA 1: SOLICITUD CREADA
    // ============================================

    @Transactional
    public Optional<AtencionSolicitud.TipoAtencion> procesarSolicitudCreada(
            SolicitudCreadaEvent evento) {

        // Evitar procesar dos veces el mismo evento
        if (atencionRepository.existsByEventId(evento.eventId())) {
            return Optional.empty();
        }

        // Aplicar regla de negocio
        AtencionSolicitud.TipoAtencion resultado;

        if ("ALTA".equalsIgnoreCase(evento.prioridadNombre().strip())
                || "ALTO".equalsIgnoreCase(evento.prioridadNombre().strip())) {
            resultado = AtencionSolicitud.TipoAtencion.ATENCION_PREFERENTE;
        } else {
            resultado = AtencionSolicitud.TipoAtencion.ATENCION_NORMAL;
        }

        // Construir registro
        AtencionSolicitud atencion = new AtencionSolicitud();

        atencion.setEventId(evento.eventId());
        atencion.setSolicitudId(evento.solicitudId());
        atencion.setPrioridadId(evento.prioridadId());
        atencion.setPrioridadNombre(evento.prioridadNombre());
        atencion.setFechaEvento(evento.fechaEvento());
        atencion.setResultado(resultado);

        // Persistir resultado
        atencionRepository.save(atencion);

        return Optional.of(resultado);
    }

    // ============================================
    // REGLA 2: CAMBIO DE ESTADO
    // ============================================

    @Transactional
    public Optional<HistorialEstadoSolicitud.ResultadoSeguimiento>
    procesarCambioEstado(SolicitudEstadoCambiadoEvent evento) {

        // Comprobar transicion de negocio
        if (!evento.estadoAnterior()
                .puedeTransicionarA(evento.estadoNuevo())) {

            throw new IllegalArgumentException(
                    "estadoNuevo: transicion de estado no permitida"
            );
        }

        // Evitar procesar dos veces el mismo evento
        if (historialRepository.existsByEventId(evento.eventId())) {
            return Optional.empty();
        }

        // Aplicar regla de negocio
        HistorialEstadoSolicitud.ResultadoSeguimiento resultado;

        if (evento.estadoNuevo() == EstadoSolicitud.RESUELTA
                || evento.estadoNuevo() == EstadoSolicitud.CERRADA) {

            resultado = HistorialEstadoSolicitud
                    .ResultadoSeguimiento.SALE_DE_ATENCION;

        } else {

            resultado = HistorialEstadoSolicitud
                    .ResultadoSeguimiento.CONTINUA_EN_SEGUIMIENTO;
        }

        // Construir registro
        HistorialEstadoSolicitud historial =
                new HistorialEstadoSolicitud();

        historial.setEventId(evento.eventId());
        historial.setSolicitudId(evento.solicitudId());
        historial.setEstadoAnterior(evento.estadoAnterior());
        historial.setEstadoNuevo(evento.estadoNuevo());
        historial.setFechaEvento(evento.fechaEvento());
        historial.setResultado(resultado);

        // Persistir resultado
        historialRepository.save(historial);

        return Optional.of(resultado);
    }
}
