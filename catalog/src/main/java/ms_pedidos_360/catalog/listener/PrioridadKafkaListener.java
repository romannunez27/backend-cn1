
package ms_pedidos_360.catalog.listener;

import jakarta.validation.Validator;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;
import ms_pedidos_360.catalog.service.RevisionPrioridadService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.time.Instant;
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
    // CONSUMIDOR: CAMBIO DE NOMBRE DE PRIORIDAD
    // ============================================

    @KafkaListener(
            id = "listener-prioridad-nombre-cambiado",
            topics = "${app.kafka.topic.prioridad-nombre-cambiado}",
            groupId = "${app.kafka.group.prioridad-nombre-cambiado}",
            concurrency = "${spring.kafka.listener.concurrency:3}"
    )
    public void consumirCambioNombre(
            @Payload PrioridadNombreCambiadoEvent evento,

            @Header(KafkaHeaders.RECEIVED_TOPIC)
            String topic,

            @Header(KafkaHeaders.RECEIVED_PARTITION)
            int partition,

            @Header(KafkaHeaders.OFFSET)
            long offset,

            @Header(
                    value = KafkaHeaders.RECEIVED_KEY,
                    required = false
            )
            String key,

            @Header(KafkaHeaders.GROUP_ID)
            String groupId) {

        String eventId = evento.eventId() == null
                ? "SIN_EVENT_ID"
                : evento.eventId().toString();

        String contexto = construirContexto(
                groupId,
                topic,
                partition,
                offset,
                key,
                eventId
        );

        // 1. Validar DTO
        if (!validar(evento, contexto)) {
            return;
        }

        // 2. Comprobar coherencia de la key
        if (!evento.prioridadId().toString().equals(key)) {

            registrarRechazo(
                    contexto,
                    "key",
                    "Debe coincidir con prioridadId"
            );

            return;
        }

        // 3. Aplicar regla y persistir en PostgreSQL
        boolean procesado =
                revisionService.procesarEvento(evento);

        // 4. Registrar resultado
        if (procesado) {

            log.info(
                    "fechaUTC={} {} resultado=PROCESADO",
                    Instant.now(),
                    contexto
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
    // VALIDACION DEL DTO
    // ============================================

    private boolean validar(
            PrioridadNombreCambiadoEvent evento,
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
    // CONTEXTO OPERATIVO
    // ============================================

    private String construirContexto(
            String groupId,
            String topic,
            int partition,
            long offset,
            String key,
            String eventId) {

        String keySegura = key == null
                ? "SIN_KEY"
                : key.matches("[0-9]{1,19}")
                ? key
                : "KEY_INVALIDA";

        return String.format(
                "servicio=catalog accion=CONSUMO " +
                        "grupo=%s topic=%s partition=%d " +
                        "offset=%d key=%s eventId=%s",
                groupId,
                topic,
                partition,
                offset,
                keySegura,
                eventId
        );
    }

    // ============================================
    // REGISTRAR RECHAZOS
    // ============================================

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
