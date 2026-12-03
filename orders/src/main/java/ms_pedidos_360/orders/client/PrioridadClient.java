
package ms_pedidos_360.orders.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class PrioridadClient {

    private final RestClient restClient;

    public PrioridadClient(
            @Value("${services.catalog.url}") String catalogUrl) {

        var factory = new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);

        this.restClient = RestClient.builder()
                .baseUrl(catalogUrl)
                .requestFactory(factory)
                .build();
    }

    public String obtenerNombre(Long prioridadId) {

        try {

            PrioridadResponse prioridad = restClient.get()
                    .uri("/v1/catalogo/prioridades/{id}", prioridadId)
                    .retrieve()
                    .body(PrioridadResponse.class);

            if (prioridad == null
                    || prioridad.nombre() == null
                    || prioridad.nombre().isBlank()) {

                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Respuesta de prioridad invalida"
                );
            }

            return prioridad.nombre();

        } catch (HttpClientErrorException.NotFound ex) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La prioridad seleccionada no existe"
            );

        } catch (RestClientException ex) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible consultar la prioridad en Catalogo"
            );
        }
    }

    public record PrioridadResponse(
            Long id,
            String nombre,
            String descripcion,
            Boolean activo
    ) {
    }
}
