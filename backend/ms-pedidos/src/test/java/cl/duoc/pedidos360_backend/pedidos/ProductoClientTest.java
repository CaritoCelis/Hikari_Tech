package cl.duoc.pedidos360_backend.pedidos;

import cl.duoc.pedidos360_backend.pedidos.client.ProductoClient;
import cl.duoc.pedidos360_backend.pedidos.config.AppConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** ms-pedidos debe reenviar el JWT del usuario al llamar a ms-productos. */
class ProductoClientTest {

    private MockRestServiceServer server;
    private ProductoClient client;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        AppConfig appConfig = mock(AppConfig.class);
        when(appConfig.getProductosServiceUrl()).thenReturn("http://productos");
        client = new ProductoClient(restTemplate, appConfig);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void descontarStock_reenviaElJwtDelUsuario() {
        Jwt jwt = Jwt.withTokenValue("token-del-cliente")
                .header("alg", "RS256").claim("sub", "cliente-1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        server.expect(requestTo("http://productos/api/productos/1/stock"))
              .andExpect(method(HttpMethod.PATCH))
              .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-del-cliente"))
              .andRespond(withSuccess());

        client.descontarStock(1L, 2);
        server.verify();
    }

    @Test
    void descontarStock_sinUsuarioAutenticado_noEnviaAuthorization() {
        server.expect(requestTo("http://productos/api/productos/1/stock"))
              .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
              .andRespond(withSuccess());

        client.descontarStock(1L, 2);
        server.verify();
    }
}
