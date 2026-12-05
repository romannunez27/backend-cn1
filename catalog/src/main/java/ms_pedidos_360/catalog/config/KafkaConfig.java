package ms_pedidos_360.catalog.config;

import org.apache.kafka.clients.consumer.ConsumerRecord;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;

import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJacksonJsonMessageConverter;
import org.springframework.kafka.support.converter.ConversionException;

import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.util.backoff.FixedBackOff;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Configuration
@EnableKafka
public class KafkaConfig {

    private static final Logger log =
            LoggerFactory.getLogger(KafkaConfig.class);

    private final JsonMapper jsonMapper =
            JsonMapper.builder().build();

    @Value("${spring.application.name}")
    private String servicio;

    private static final Set<String> CAMPOS_PERMITIDOS = Set.of(
            "eventId",
            "fechaEvento",
            "solicitudId",
            "prioridadId",
            "prioridadNombre",
            "estadoAnterior",
            "estadoNuevo",
            "nombreAnterior",
            "nombreNuevo"
    );

    // ============================================
    // CONVERSION JSON
    // ============================================

    @Bean
    public RecordMessageConverter kafkaMessageConverter() {

        return new StringJacksonJsonMessageConverter();
    }

    // ============================================
    // MANEJO DE ERRORES Y REINTENTOS
    // ============================================

    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {

        DefaultErrorHandler handler = new DefaultErrorHandler(
                (registro, error) -> {

                    boolean invalido = esErrorContrato(error);

                    log.error(
                            "fechaUTC={} {} resultado={} " +
                                    "campo={} motivo={} destino=LOG",
                            Instant.now(),
                            construirContexto(registro, error),
                            invalido
                                    ? "RECHAZADO"
                                    : "FALLO_DEFINITIVO",
                            invalido
                                    ? obtenerCampo(error)
                                    : "PROCESAMIENTO",
                            obtenerCausa(error)
                    );

                },
                new FixedBackOff(1000L, 2L)
        );

        // Los errores de contrato no requieren reintentos
        handler.addNotRetryableExceptions(
                IllegalArgumentException.class,
                JacksonException.class,
                ConversionException.class,
                MessageConversionException.class
        );

        // No reiniciar los reintentos si cambia la excepcion
        handler.setResetStateOnExceptionChange(false);

        // Permitir avanzar despues de registrar el fallo
        handler.setAckAfterHandle(true);

        // Registrar cada intento fallido
        handler.setRetryListeners(
                (registro, error, intento) -> {

                    log.warn(
                            "fechaUTC={} {} " +
                                    "resultado=INTENTO_FALLIDO " +
                                    "intento={} motivo={}",
                            Instant.now(),
                            construirContexto(registro, error),
                            intento,
                            obtenerCausa(error)
                    );

                }
        );

        return handler;
    }

    // ============================================
    // CONTEXTO OPERATIVO
    // ============================================

    private String construirContexto(
            ConsumerRecord<?, ?> registro,
            Throwable error) {

        return String.format(
                "servicio=%s accion=CONSUMO " +
                        "grupo=%s topic=%s partition=%d " +
                        "offset=%d key=%s eventId=%s",
                servicio,
                obtenerGrupo(error),
                registro.topic(),
                registro.partition(),
                registro.offset(),
                obtenerKeySegura(registro),
                obtenerEventId(registro)
        );
    }

    // ============================================
    // IDENTIFICAR GRUPO
    // ============================================

    private String obtenerGrupo(Throwable error) {

        Throwable causa = error;

        while (causa != null) {

            if (causa instanceof ListenerExecutionFailedException ex
                    && ex.getGroupId() != null) {

                return ex.getGroupId();
            }

            causa = causa.getCause();
        }

        return "NO_DISPONIBLE";
    }

    // ============================================
    // RECUPERAR EVENT ID DESDE JSON
    // ============================================

    private String obtenerEventId(
            ConsumerRecord<?, ?> registro) {

        if (!(registro.value() instanceof String json)) {
            return "NO_DISPONIBLE";
        }

        try {

            var nodo = jsonMapper.readTree(json)
                    .path("eventId");

            if (!nodo.isTextual()) {
                return "NO_DISPONIBLE";
            }

            return UUID.fromString(
                    nodo.asString()
            ).toString();

        } catch (RuntimeException error) {

            return "NO_DISPONIBLE";
        }
    }

    // ============================================
    // PROTEGER INFORMACION EN LOS LOGS
    // ============================================

    private String obtenerKeySegura(
            ConsumerRecord<?, ?> registro) {

        if (registro.key() == null) {
            return "SIN_KEY";
        }

        String key = registro.key().toString();

        return key.matches("[0-9]{1,19}")
                ? key
                : "KEY_INVALIDA";
    }

    // ============================================
    // CLASIFICAR ERROR
    // ============================================

    private boolean esErrorContrato(Throwable error) {

        Throwable causa = error;

        while (causa != null) {

            if (causa instanceof JacksonException
                    || causa instanceof ConversionException
                    || causa instanceof MessageConversionException
                    || causa instanceof IllegalArgumentException) {

                return true;
            }

            causa = causa.getCause();
        }

        return false;
    }

    // ============================================
    // IDENTIFICAR CAMPO INVALIDO
    // ============================================

    private String obtenerCampo(Throwable error) {

        Throwable causa = error;

        while (causa != null) {

            if (causa instanceof JacksonException ex) {

                for (var referencia : ex.getPath()) {

                    String campo =
                            referencia.getPropertyName();

                    if (campo != null
                            && CAMPOS_PERMITIDOS.contains(campo)) {

                        return campo;
                    }
                }
            }

            causa = causa.getCause();
        }

        return "payload";
    }

    // ============================================
    // IDENTIFICAR CAUSA SIN EXPONER DATOS
    // ============================================

    private String obtenerCausa(Throwable error) {

        Throwable causa = error;

        while (causa.getCause() != null) {

            causa = causa.getCause();
        }

        return causa.getClass().getSimpleName();
    }
}
