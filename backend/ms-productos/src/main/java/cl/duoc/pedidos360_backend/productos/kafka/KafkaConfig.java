package cl.duoc.pedidos360_backend.productos.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Configuración de Kafka para ms-productos.
 *
 * Declara los tópicos del dominio con 3 particiones y factor de replicación 3,
 * alineados con el clúster de 3 brokers definido en docker-compose.kafka.yml.
 *
 *   productos-eventos       → creación, actualización y eliminación de productos
 *   productos-inventario    → cambios de stock e inventario
 *   productos-eventos.DLT   → Dead-Letter Topic de productos-eventos
 *   productos-inventario.DLT → Dead-Letter Topic de productos-inventario
 *
 * Los DLT reciben los mensajes que fallan tras agotar los reintentos
 * configurados en KafkaConsumerConfig. Permiten reprocesarlos o
 * inspeccionarlos via Kafka UI sin perder información.
 */
@Configuration
public class KafkaConfig {

    @Value("${app.kafka.topics.productos-eventos:productos-eventos}")
    private String topicProductosEventos;

    @Value("${app.kafka.topics.productos-inventario:productos-inventario}")
    private String topicProductosInventario;

    /**
     * Tópico de eventos de productos.
     * 3 particiones permiten paralelismo al consumir catálogo.
     * 3 réplicas garantizan alta disponibilidad ante fallo de brokers.
     */
    @Bean
    public NewTopic topicProductosEventos() {
        return TopicBuilder.name(topicProductosEventos)
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(7 * 24 * 60 * 60 * 1000L)) // 7 días
                .config("cleanup.policy", "delete")
                .build();
    }

    /**
     * Tópico de inventario de productos.
     * Se mantiene con cleanup.policy=compact para conservar siempre
     * el último estado del stock de cada producto (clave = productoId).
     */
    @Bean
    public NewTopic topicProductosInventario() {
        return TopicBuilder.name(topicProductosInventario)
                .partitions(3)
                .replicas(3)
                .config("cleanup.policy", "compact")
                .config("min.cleanable.dirty.ratio", "0.1")
                .build();
    }

    /**
     * Dead-Letter Topic para productos-eventos.
     * Recibe mensajes que fallaron tras 3 reintentos.
     * La convención <topico>.DLT es estándar de Spring Kafka
     * y es usada automáticamente por DeadLetterPublishingRecoverer.
     * Retención de 30 días para diagnóstico y reprocesamiento.
     */
    @Bean
    public NewTopic topicProductosEventosDlt() {
        return TopicBuilder.name(topicProductosEventos + ".DLT")
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(30L * 24 * 60 * 60 * 1000L)) // 30 días
                .config("cleanup.policy", "delete")
                .build();
    }

    /**
     * Dead-Letter Topic para productos-inventario.
     * Usa cleanup.policy=delete (no compact) para conservar el historial
     * completo de errores con sus cabeceras de diagnóstico.
     */
    @Bean
    public NewTopic topicProductosInventarioDlt() {
        return TopicBuilder.name(topicProductosInventario + ".DLT")
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(30L * 24 * 60 * 60 * 1000L)) // 30 días
                .config("cleanup.policy", "delete")
                .build();
    }
}
