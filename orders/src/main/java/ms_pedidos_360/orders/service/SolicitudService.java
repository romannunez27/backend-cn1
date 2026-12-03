package ms_pedidos_360.orders.service;

import ms_pedidos_360.orders.client.PrioridadClient;
import ms_pedidos_360.orders.dto.CrearSolicitudRequest;
import ms_pedidos_360.orders.event.SolicitudCreadaEvent;
import ms_pedidos_360.orders.event.SolicitudEstadoCambiadoEvent;
import ms_pedidos_360.orders.exception.CategoriaLocalNoEncontradaException;
import ms_pedidos_360.orders.exception.EstadoSolicitudInvalidoException;
import ms_pedidos_360.orders.exception.SolicitudNoEncontradaException;
import ms_pedidos_360.orders.exception.SolicitudYaAsignadaException;
import ms_pedidos_360.orders.model.EstadoSolicitud;
import ms_pedidos_360.orders.model.Solicitud;
import ms_pedidos_360.orders.repository.SolicitudRepository;
import ms_pedidos_360.orders.repository.CategoriaLocalRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SolicitudService {

    private final SolicitudRepository solicitudRepository;
    private final CategoriaLocalRepository categoriaLocalRepository;
    private final PrioridadClient prioridadClient;
    private final ApplicationEventPublisher eventPublisher;

    public SolicitudService(
            SolicitudRepository solicitudRepository,
            CategoriaLocalRepository categoriaLocalRepository,
            PrioridadClient prioridadClient,
            ApplicationEventPublisher eventPublisher) {

        this.solicitudRepository = solicitudRepository;
        this.categoriaLocalRepository = categoriaLocalRepository;
        this.prioridadClient = prioridadClient;
        this.eventPublisher = eventPublisher;
    }

    // ============================================
    // LISTAR SOLICITUDES
    // ============================================

    public List<Solicitud> listarTodas() {
        return solicitudRepository.findAllByOrderByFechaCreacionDesc();
    }

    public List<Solicitud> listarMias(String usuarioSolicitante) {
        return solicitudRepository
                .findByUsuarioSolicitanteOrderByFechaCreacionDesc(
                        usuarioSolicitante
                );
    }

    public List<Solicitud> listarAsignadas(String operador) {
        return solicitudRepository
                .findByOperadorAsignadoOrderByFechaCreacionDesc(
                        operador
                );
    }

    public List<Solicitud> listarDisponibles() {
        return solicitudRepository
                .findByOperadorAsignadoIsNullAndEstadoOrderByFechaCreacionDesc(
                        EstadoSolicitud.CREADA
                );
    }

    public Solicitud buscarPorId(Long id) {
        return solicitudRepository.findById(id)
                .orElseThrow(() ->
                        new SolicitudNoEncontradaException(
                                "Solicitud no encontrada con id: " + id
                        )
                );
    }

    // ============================================
    // CREAR SOLICITUD - RABBITMQ EP2 Y KAFKA EP3
    // ============================================

    @Transactional
    public Solicitud crear(CrearSolicitudRequest request) {

        // EP2: Validar categoria sincronizada por RabbitMQ
        boolean categoriaExiste =
                categoriaLocalRepository.existsByCategoriaId(
                        request.categoriaId()
                );

        if (!categoriaExiste) {
            throw new CategoriaLocalNoEncontradaException(
                    "La categoría seleccionada todavía no está "
                            + "disponible en el catálogo local de Solicitudes. "
                            + "Intente nuevamente más tarde."
            );
        }

        // EP3: Consultar nombre de prioridad en Catalogo
        String prioridadNombre = prioridadClient.obtenerNombre(
                request.prioridadId()
        );

        Solicitud solicitud = new Solicitud();

        solicitud.setTitulo(request.titulo());
        solicitud.setDescripcion(request.descripcion());
        solicitud.setCategoriaId(request.categoriaId());
        solicitud.setPrioridadId(request.prioridadId());
        solicitud.setUsuarioSolicitante(request.usuarioSolicitante());

        solicitud.setEstado(EstadoSolicitud.CREADA);
        solicitud.setOperadorAsignado(null);
        solicitud.setDetalleAtencion(null);

        // Persistir solicitud en RDS
        Solicitud guardada = solicitudRepository.save(solicitud);

        // EP3: Construir evento Kafka
        SolicitudCreadaEvent evento = new SolicitudCreadaEvent(
                UUID.randomUUID(),
                Instant.now(),
                guardada.getId(),
                guardada.getPrioridadId(),
                prioridadNombre
        );

        // Publicar evento interno de Spring
        // Kafka lo enviara despues del commit
        eventPublisher.publishEvent(evento);

        return guardada;
    }

    // ============================================
    // ACTUALIZAR ESTADO - KAFKA EP3
    // ============================================

    @Transactional
    public Solicitud actualizarEstado(
            Long id,
            EstadoSolicitud nuevoEstado) {

        Solicitud solicitud = buscarPorId(id);

        EstadoSolicitud estadoActual = solicitud.getEstado();

        if (!estadoActual.puedeTransicionarA(nuevoEstado)) {

            throw new EstadoSolicitudInvalidoException(
                    "No se permite cambiar el estado de "
                            + estadoActual
                            + " a "
                            + nuevoEstado
            );
        }

        solicitud.setEstado(nuevoEstado);

        // Persistir cambio de estado
        Solicitud guardada = solicitudRepository.save(solicitud);

        // EP3: Construir evento de cambio de estado
        SolicitudEstadoCambiadoEvent evento =
                new SolicitudEstadoCambiadoEvent(
                        UUID.randomUUID(),
                        Instant.now(),
                        guardada.getId(),
                        estadoActual,
                        guardada.getEstado()
                );

        eventPublisher.publishEvent(evento);

        return guardada;
    }

    // ============================================
    // ASIGNAR OPERADOR - KAFKA EP3
    // ============================================

    @Transactional
    public Solicitud asignarOperador(
            Long id,
            String operador) {

        Solicitud solicitud = buscarPorId(id);

        if (solicitud.getOperadorAsignado() != null
                && !solicitud.getOperadorAsignado().isBlank()) {

            throw new SolicitudYaAsignadaException(
                    "La solicitud ya se encuentra asignada al operador: "
                            + solicitud.getOperadorAsignado()
            );
        }

        if (!solicitud.getEstado()
                .puedeTransicionarA(EstadoSolicitud.ASIGNADA)) {

            throw new EstadoSolicitudInvalidoException(
                    "La solicitud no puede ser asignada "
                            + "porque se encuentra en estado "
                            + solicitud.getEstado()
            );
        }

        // EP3: Conservar estado anterior
        EstadoSolicitud estadoAnterior = solicitud.getEstado();

        solicitud.setOperadorAsignado(operador);
        solicitud.setEstado(EstadoSolicitud.ASIGNADA);

        Solicitud guardada = solicitudRepository.save(solicitud);

        // EP3: Generar evento por cambio de estado
        SolicitudEstadoCambiadoEvent evento =
                new SolicitudEstadoCambiadoEvent(
                        UUID.randomUUID(),
                        Instant.now(),
                        guardada.getId(),
                        estadoAnterior,
                        guardada.getEstado()
                );

        eventPublisher.publishEvent(evento);

        return guardada;
    }

    // ============================================
    // REGISTRAR ATENCION - EP2
    // ============================================

    public Solicitud registrarAtencion(
            Long id,
            String detalleAtencion) {

        Solicitud solicitud = buscarPorId(id);

        if (solicitud.getEstado() == EstadoSolicitud.CANCELADA
                || solicitud.getEstado() == EstadoSolicitud.CERRADA) {

            throw new EstadoSolicitudInvalidoException(
                    "No se puede registrar atención en una solicitud en estado "
                            + solicitud.getEstado()
            );
        }

        solicitud.setDetalleAtencion(detalleAtencion);

        return solicitudRepository.save(solicitud);
    }
}
