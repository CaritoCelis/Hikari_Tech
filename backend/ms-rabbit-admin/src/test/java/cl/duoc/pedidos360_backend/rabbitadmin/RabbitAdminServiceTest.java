package cl.duoc.pedidos360_backend.rabbitadmin;

import cl.duoc.pedidos360_backend.rabbitadmin.dto.CrearColaRequest;
import cl.duoc.pedidos360_backend.rabbitadmin.service.RabbitAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** RabbitAdminService traduce cada operación a la API Management de RabbitMQ. */
class RabbitAdminServiceTest {

    private MockRestServiceServer server;
    private RabbitAdminService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://rabbit/api");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new RabbitAdminService(builder.build());
    }

    @Test
    void listarColas_consultaLaApiDeColas() {
        server.expect(requestTo("http://rabbit/api/queues"))
              .andExpect(method(HttpMethod.GET))
              .andRespond(withSuccess("[{\"name\":\"pedidos.notificacion\"}]", MediaType.APPLICATION_JSON));

        String colas = service.listarColas();

        assertEquals("[{\"name\":\"pedidos.notificacion\"}]", colas);
        server.verify();
    }

    @Test
    void crearCola_haceUnPutEnElVhostPorDefecto() {
        CrearColaRequest request = new CrearColaRequest();
        request.setNombre("cola.prueba");

        server.expect(requestTo("http://rabbit/api/queues/%2F/cola.prueba"))
              .andExpect(method(HttpMethod.PUT))
              .andExpect(jsonPath("$.durable").value(true))
              .andRespond(withStatus(org.springframework.http.HttpStatus.CREATED));

        service.crearCola(request);
        server.verify();
    }

    @Test
    void eliminarCola_inexistente_lanza404() {
        server.expect(requestTo("http://rabbit/api/queues/%2F/no.existe"))
              .andExpect(method(HttpMethod.DELETE))
              .andRespond(withResourceNotFound());

        assertThrows(HttpClientErrorException.NotFound.class, () -> service.eliminarCola("no.existe"));
    }
}
