package cl.duoc.pedidos360_backend.pedidos.client;

import cl.duoc.pedidos360_backend.pedidos.config.AppConfig;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Cliente HTTP para comunicarse con ms-productos.
 *
 * Reenvía el JWT del usuario (header Authorization: Bearer) que llegó a
 * ms-pedidos, para que ms-productos lo valide cuando corre con Cognito.
 * En modo local sin JWT no hay token y la llamada va sin header.
 */
@Component
public class ProductoClient {

    private final RestTemplate restTemplate;
    private final AppConfig appConfig;

    public ProductoClient(RestTemplate restTemplate, AppConfig appConfig) {
        this.restTemplate = restTemplate;
        this.appConfig = appConfig;
    }

    public ProductoDTO obtenerProducto(Long productoId) {
        try {
            String url = appConfig.getProductosServiceUrl() + "/api/productos/" + productoId;
            HttpEntity<Void> request = new HttpEntity<>(headersConToken());
            return restTemplate.exchange(url, HttpMethod.GET, request, ProductoDTO.class).getBody();
        } catch (RestClientException e) {
            throw new IllegalStateException(
                    "No se pudo obtener el producto " + productoId + " desde ms-productos", e);
        }
    }

    public void descontarStock(Long productoId, int cantidad) {
        try {
            String url = appConfig.getProductosServiceUrl() + "/api/productos/" + productoId + "/stock";
            HttpHeaders headers = headersConToken();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Integer>> request =
                    new HttpEntity<>(Map.of("cantidad", cantidad), headers);
            restTemplate.exchange(url, HttpMethod.PATCH, request, Void.class);
        } catch (RestClientException e) {
            throw new IllegalStateException(
                    "No se pudo descontar stock del producto " + productoId, e);
        }
    }

    /** Headers con el JWT del usuario actual, si la petición venía autenticada. */
    private HttpHeaders headersConToken() {
        HttpHeaders headers = new HttpHeaders();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            headers.setBearerAuth(jwtAuth.getToken().getTokenValue());
        }
        return headers;
    }
}
