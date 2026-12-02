package cl.duoc.pedidos360_backend.pedidos.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Configuración de Kafka para ms-pedidos.
 *
 * Declara los tópicos del dominio con 3 particiones y factor de replicación 3,
 * alineados con el clúster de 3 brokers definido en docker-compose.kafka.yml.
 *
 *   pedidos-eventos       → eventos de creación y actualización de pedidos
 *   pedidos-auditoria     → registro de cambios de estado para auditoría
 *   pedidos-eventos.DLT   → Dead-Letter Topic de pedidos-eventos
 *   pedidos-auditoria.DLT → Dead-Letter Topic de pedidos-auditoria
 *
 * Los DLT reciben los mensajes que fallan tras agotar los reintentos
 * configurados en KafkaConsumerConfig. Permiten reprocesarlos o
 * inspeccionarlos via Kafka UI sin perder información.
 */
@Configuration
public class KafkaConfig {

    @Value("${app.kafka.topics.pedidos-eventos:pedidos-eventos}")
    private String topicPedidosEventos;

    @Value("${app.kafka.topics.pedidos-auditoria:pedidos-auditoria}")
    private String topicPedidosAuditoria;

    /**
     * Tópico de eventos de pedidos.
     * 3 particiones permiten paralelismo en el consumo.
     * 3 réplicas garantizan tolerancia a fallos de hasta 2 brokers.
     */
    @Bean
    public NewTopic topicPedidosEventos() {
        return TopicBuilder.name(topicPedidosEventos)
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(7 * 24 * 60 * 60 * 1000L)) // 7 días
                .config("cleanup.policy", "delete")
                .build();
    }

    /**
     * Tópico de auditoría de pedidos.
     * Misma configuración de particiones y réplicas para consistencia del clúster.
     * Retención extendida a 30 días para cumplir requisitos de auditoría.
     */
    @Bean
    public NewTopic topicPedidosAuditoria() {
        return TopicBuilder.name(topicPedidosAuditoria)
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(30L * 24 * 60 * 60 * 1000L)) // 30 días
                .config("cleanup.policy", "delete")
                .build();
    }

    /**
     * Dead-Letter Topic para pedidos-eventos.
     * Recibe mensajes que fallaron tras 3 reintentos.
     * La convención <topico>.DLT es estándar de Spring Kafka
     * y es usada automáticamente por DeadLetterPublishingRecoverer.
     * Retención de 30 días para permitir diagnóstico y reprocesamiento.
     */
    @Bean
    public NewTopic topicPedidosEventosDlt() {
        return TopicBuilder.name(topicPedidosEventos + ".DLT")
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(30L * 24 * 60 * 60 * 1000L)) // 30 días
                .config("cleanup.policy", "delete")
                .build();
    }

    /**
     * Dead-Letter Topic para pedidos-auditoria.
     * Retención de 30 días para mantener consistencia con el tópico origen.
     */
    @Bean
    public NewTopic topicPedidosAuditoriaDlt() {
        return TopicBuilder.name(topicPedidosAuditoria + ".DLT")
                .partitions(3)
                .replicas(3)
                .config("retention.ms", String.valueOf(30L * 24 * 60 * 60 * 1000L)) // 30 días
                .config("cleanup.policy", "delete")
                .build();
    }
}
