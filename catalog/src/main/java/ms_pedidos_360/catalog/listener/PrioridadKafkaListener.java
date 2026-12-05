package ms_pedidos_360.catalog.listener;

import jakarta.validation.Validator;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;
import ms_pedidos_360.catalog.service.RevisionPrioridadService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class PrioridadKafkaListener {

    private static final Logger log =
            LoggerFactory.getLogger(PrioridadKafkaListener.class);

    private final RevisionPrioridadService revisionService;
    private final Validator validator;

    public PrioridadKafkaListener(
            RevisionPrioridadService revisionService,
            Validator validator) {

        this.revisionService = revisionService;
        this.validator = validator;
    }

    // ============================================
    // CONSUMIDOR 3: CAMBIO DE NOMBRE DE PRIORIDAD
    // ============================================

    @KafkaListener(
            id = "listener-prioridad-nombre-cambiado",
            topics = "${app.kafka.topic.prioridad-nombre-cambiado}",
            groupId = "${app.kafka.group.prioridad-nombre-cambiado}",
            concurrency = "${KAFKA_CONCURRENCY:3}"
    )
    public void consumirCambioNombre(
            @Payload PrioridadNombreCambiadoEvent evento,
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

        // ========================================
        // VALIDAR DTO
        // ========================================

        var errores = validator.validate(evento);

        if (!errores.isEmpty()) {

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

            return;
        }

        // ========================================
        // VALIDAR KEY
        // ========================================

        if (!evento.prioridadId().toString().equals(key)) {

            registrarRechazo(
                    contexto,
                    "key",
                    "Debe coincidir con prioridadId"
            );

            return;
        }

        // ========================================
        // VALIDAR CAMBIO REAL DE NOMBRE
        // ========================================

        if (evento.nombreAnterior().equals(evento.nombreNuevo())) {

            registrarRechazo(
                    contexto,
                    "nombreNuevo",
                    "Debe ser diferente al nombre anterior"
            );

            return;
        }

        // ========================================
        // APLICAR REGLA Y PERSISTIR
        // ========================================

        var resultado =
                revisionService.procesarCambioNombre(evento);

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
                "servicio=catalog accion=CONSUMO " +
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
}
