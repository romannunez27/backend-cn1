package ms_pedidos_360.orders.listener;

import jakarta.validation.Validator;

import ms_pedidos_360.orders.event.SolicitudCreadaEvent;
import ms_pedidos_360.orders.event.SolicitudEstadoCambiadoEvent;
import ms_pedidos_360.orders.service.SeguimientoSolicitudService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class SolicitudKafkaListener {

    private static final Logger log =
            LoggerFactory.getLogger(SolicitudKafkaListener.class);

    private final SeguimientoSolicitudService seguimientoService;
    private final Validator validator;

    // EP3: Retraso configurable para pruebas de consumer lag
    @Value("${app.kafka.delay.solicitud-creada-ms:0}")
    private long delaySolicitudCreadaMs;

    public SolicitudKafkaListener(
            SeguimientoSolicitudService seguimientoService,
            Validator validator) {

        this.seguimientoService = seguimientoService;
        this.validator = validator;
    }

    // ============================================
    // CONSUMIDOR 1: SOLICITUD CREADA
    // ============================================

    @KafkaListener(
            id = "listener-solicitud-creada",
            topics = "${app.kafka.topic.solicitud-creada}",
            groupId = "${app.kafka.group.solicitud-creada}",
            concurrency = "${app.kafka.concurrency.solicitud-creada}"
    )
    public void consumirSolicitudCreada(
            @Payload SolicitudCreadaEvent evento,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(
                    value = KafkaHeaders.RECEIVED_KEY,
                    required = false
            ) String key,
            @Header(KafkaHeaders.GROUP_ID) String groupId)
            throws InterruptedException {

        String contexto = construirContexto(
                groupId,
                topic,
                partition,
                offset,
                key,
                evento.eventId()
        );

        // Validar contrato antes de aplicar la regla
        if (!validar(evento, contexto)) {
            return;
        }

        // Comprobar coherencia de la key
        if (!evento.solicitudId().toString().equals(key)) {

            registrarRechazo(
                    contexto,
                    "key",
                    "Debe coincidir con solicitudId"
            );

            return;
        }

        // ========================================
        // EP3: SIMULAR PROCESAMIENTO LENTO
        // ========================================

        if (delaySolicitudCreadaMs > 0) {
            Thread.sleep(delaySolicitudCreadaMs);
        }

        // Aplicar regla y persistir en RDS
        var resultado =
                seguimientoService.procesarSolicitudCreada(evento);

        registrarResultado(contexto, resultado);
    }

    // ============================================
    // CONSUMIDOR 2: CAMBIO DE ESTADO
    // ============================================

    @KafkaListener(
            id = "listener-solicitud-estado-cambiado",
            topics = "${app.kafka.topic.solicitud-estado-cambiado}",
            groupId = "${app.kafka.group.solicitud-estado-cambiado}",
            concurrency = "${KAFKA_CONCURRENCY:3}"
    )
    public void consumirCambioEstado(
            @Payload SolicitudEstadoCambiadoEvent evento,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(
                    value = KafkaHeaders.RECEIVED_KEY,
                    required = false
            ) String key,
            @Header(KafkaHeaders.GROUP_ID) String groupId) {

        String contexto = construirContexto(
                groupId,
                topic,
                partition,
                offset,
                key,
                evento.eventId()
        );

        // Validar contrato
        if (!validar(evento, contexto)) {
            return;
        }

        // Validar key
        if (!evento.solicitudId().toString().equals(key)) {

            registrarRechazo(
                    contexto,
                    "key",
                    "Debe coincidir con solicitudId"
            );

            return;
        }

        // Validar transicion de estado
        if (!evento.estadoAnterior()
                .puedeTransicionarA(evento.estadoNuevo())) {

            registrarRechazo(
                    contexto,
                    "estadoNuevo",
                    "Transicion de estado no permitida"
            );

            return;
        }

        // Aplicar regla y persistir en RDS
        var resultado =
                seguimientoService.procesarCambioEstado(evento);

        registrarResultado(contexto, resultado);
    }

    // ============================================
    // VALIDACION DE DTO
    // ============================================

    private boolean validar(
            Object evento,
            String contexto) {

        var errores = validator.validate(evento);

        if (errores.isEmpty()) {
            return true;
        }

        String detalle = errores.stream()
                .map(error ->
                        error.getPropertyPath()
                                + ": "
                                + error.getMessage()
                )
                .sorted()
                .collect(Collectors.joining("; "));

        log.warn(
                "fechaUTC={} {} resultado=RECHAZADO motivo={}",
                Instant.now(),
                contexto,
                detalle
        );

        return false;
    }

    // ============================================
    // LOGS OPERATIVOS
    // ============================================

    private String construirContexto(
            String groupId,
            String topic,
            int partition,
            long offset,
            String key,
            UUID eventId) {

        String keySegura = key == null
                ? "SIN_KEY"
                : key.matches("[0-9]{1,19}")
                  ? key
                  : "KEY_INVALIDA";

        return String.format(
                "servicio=orders accion=CONSUMO " +
                        "grupo=%s topic=%s partition=%d offset=%d " +
                        "key=%s eventId=%s",
                groupId,
                topic,
                partition,
                offset,
                keySegura,
                eventId
        );
    }

    private void registrarRechazo(
            String contexto,
            String campo,
            String motivo) {

        log.warn(
                "fechaUTC={} {} resultado=RECHAZADO " +
                        "campo={} motivo={}",
                Instant.now(),
                contexto,
                campo,
                motivo
        );
    }

    private void registrarResultado(
            String contexto,
            Optional<? extends Enum<?>> resultado) {

        if (resultado.isPresent()) {

            log.info(
                    "fechaUTC={} {} resultado=PROCESADO decision={}",
                    Instant.now(),
                    contexto,
                    resultado.get().name()
            );

        } else {

            log.info(
                    "fechaUTC={} {} resultado=DUPLICADO",
                    Instant.now(),
                    contexto
            );
        }
    }
}
