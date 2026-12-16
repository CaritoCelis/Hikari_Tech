package cl.duoc.pedidos360_backend.pedidos;

import cl.duoc.pedidos360_backend.pedidos.config.CorsConfig;
import cl.duoc.pedidos360_backend.pedidos.config.SecurityConfig;
import cl.duoc.pedidos360_backend.pedidos.controller.PedidoController;
import cl.duoc.pedidos360_backend.pedidos.service.PedidoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Con Cognito activo (JWK_SET_URI definido): sin token → 401, y el preflight CORS pasa. */
@WebMvcTest(controllers = PedidoController.class,
        properties = "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost/jwks")
@Import({SecurityConfig.class, CorsConfig.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private PedidoService pedidoService;

    @Test
    void crearPedido_sinToken_devuelve401() throws Exception {
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void preflightCors_desdeElFrontendLocal_esAceptado() throws Exception {
        mvc.perform(options("/api/pedidos")
                .header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type"))
           .andExpect(status().isOk())
           .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }
}
