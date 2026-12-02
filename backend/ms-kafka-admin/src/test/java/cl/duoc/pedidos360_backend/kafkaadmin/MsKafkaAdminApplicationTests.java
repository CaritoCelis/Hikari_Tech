package cl.duoc.pedidos360_backend.kafkaadmin;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.kafka.bootstrap-servers=localhost:9092",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri="
})
class MsKafkaAdminApplicationTests {

    @Test
    void contextLoads() {
    }
}
