package ms_pedidos_360.orders.publisher;

import ms_pedidos_360.orders.event.SolicitudCreadaEvent;
import ms_pedidos_360.orders.event.SolicitudEstadoCambiadoEvent;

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
public class SolicitudKafkaPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(SolicitudKafkaPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.kafka.topic.solicitud-creada}")
    private String topicSolicitudCreada;

    @Value("${app.kafka.topic.solicitud-estado-cambiado}")
    private String topicEstadoCambiado;

    public SolicitudKafkaPublisher(
            KafkaTemplate<String, String> kafkaTemplate) {

        this.kafkaTemplate = kafkaTemplate;
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT)
    public void alCrearSolicitud(SolicitudCreadaEvent evento) {

        publicarSolicitudCreada(evento);
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT)
    public void alCambiarEstado(SolicitudEstadoCambiadoEvent evento) {

        publicarCambioEstado(evento);
    }

    // ============================================
    // EVENTO 1: SOLICITUD CREADA
    // ============================================

    public CompletableFuture<SendResult<String, String>>
    publicarSolicitudCreada(SolicitudCreadaEvent evento) {

        return publicar(
                topicSolicitudCreada,
                evento.solicitudId().toString(),
                evento.eventId(),
                evento
        );
    }

    // ============================================
    // EVENTO 2: CAMBIO DE ESTADO
    // ============================================

    public CompletableFuture<SendResult<String, String>>
    publicarCambioEstado(SolicitudEstadoCambiadoEvent evento) {

        return publicar(
                topicEstadoCambiado,
                evento.solicitudId().toString(),
                evento.eventId(),
                evento
        );
    }

    // ============================================
    // PUBLICACION Y CONFIRMACION KAFKA
    // ============================================

    private CompletableFuture<SendResult<String, String>> publicar(
            String topic,
            String key,
            UUID eventId,
            Object evento) {

        try {

            Message<?> mensaje = MessageBuilder
                    .withPayload(evento)
                    .setHeader(KafkaHeaders.TOPIC, topic)
                    .setHeader(KafkaHeaders.KEY, key)
                    .build();

            return kafkaTemplate.send(mensaje)
                    .whenComplete((resultado, error) -> {

                        if (error != null) {

                            log.error(
                                    "fechaUTC={} servicio=orders " +
                                            "accion=PRODUCCION topic={} key={} " +
                                            "eventId={} resultado=FALLO motivo={}",
                                    Instant.now(),
                                    topic,
                                    key,
                                    eventId,
                                    error.getClass().getSimpleName()
                            );

                        } else {

                            var metadata =
                                    resultado.getRecordMetadata();

                            log.info(
                                    "fechaUTC={} servicio=orders " +
                                            "accion=PRODUCCION topic={} " +
                                            "partition={} offset={} key={} " +
                                            "eventId={} resultado=CONFIRMADO",
                                    Instant.now(),
                                    metadata.topic(),
                                    metadata.partition(),
                                    metadata.offset(),
                                    key,
                                    eventId
                            );
                        }
                    });

        } catch (RuntimeException error) {

            log.error(
                    "fechaUTC={} servicio=orders " +
                            "accion=PRODUCCION topic={} key={} " +
                            "eventId={} resultado=FALLO motivo={}",
                    Instant.now(),
                    topic,
                    key,
                    eventId,
                    error.getClass().getSimpleName()
            );

            return CompletableFuture.failedFuture(error);
        }
    }
}
