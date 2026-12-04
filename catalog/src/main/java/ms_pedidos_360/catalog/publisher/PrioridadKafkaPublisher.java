
package ms_pedidos_360.catalog.publisher;

import ms_pedidos_360.catalog.event.PrioridadNombreCambiadoEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Component
public class PrioridadKafkaPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(PrioridadKafkaPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.kafka.topic.prioridad-nombre-cambiado}")
    private String topicPrioridadNombreCambiado;

    public PrioridadKafkaPublisher(
            KafkaTemplate<String, String> kafkaTemplate) {

        this.kafkaTemplate = kafkaTemplate;
    }

    // ============================================
    // EVENTO: CAMBIO DE NOMBRE DE PRIORIDAD
    // ============================================

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT)
    public void alCambiarNombrePrioridad(
            PrioridadNombreCambiadoEvent evento) {

        publicarCambioNombrePrioridad(evento);
    }

    // ============================================
    // PUBLICACION EN KAFKA
    // ============================================

    public CompletableFuture<SendResult<String, String>>
    publicarCambioNombrePrioridad(
            PrioridadNombreCambiadoEvent evento) {

        String key = evento.prioridadId().toString();

        try {

            Message<?> mensaje = MessageBuilder
                    .withPayload(evento)
                    .setHeader(
                            KafkaHeaders.TOPIC,
                            topicPrioridadNombreCambiado
                    )
                    .setHeader(
                            KafkaHeaders.KEY,
                            key
                    )
                    .build();

            return kafkaTemplate.send(mensaje)
                    .whenComplete((resultado, error) -> {

                        if (error != null) {

                            log.error(
                                    "fechaUTC={} servicio=catalog " +
                                            "accion=PRODUCCION topic={} key={} " +
                                            "eventId={} resultado=FALLO motivo={}",
                                    Instant.now(),
                                    topicPrioridadNombreCambiado,
                                    key,
                                    evento.eventId(),
                                    error.getClass().getSimpleName()
                            );

                        } else {

                            var metadata =
                                    resultado.getRecordMetadata();

                            log.info(
                                    "fechaUTC={} servicio=catalog " +
                                            "accion=PRODUCCION topic={} " +
                                            "partition={} offset={} key={} " +
                                            "eventId={} resultado=CONFIRMADO",
                                    Instant.now(),
                                    metadata.topic(),
                                    metadata.partition(),
                                    metadata.offset(),
                                    key,
                                    evento.eventId()
                            );
                        }
                    });

        } catch (RuntimeException error) {

            log.error(
                    "fechaUTC={} servicio=catalog " +
                            "accion=PRODUCCION topic={} key={} " +
                            "eventId={} resultado=FALLO motivo={}",
                    Instant.now(),
                    topicPrioridadNombreCambiado,
                    key,
                    evento.eventId(),
                    error.getClass().getSimpleName()
            );

            return CompletableFuture.failedFuture(error);
        }
    }
}
