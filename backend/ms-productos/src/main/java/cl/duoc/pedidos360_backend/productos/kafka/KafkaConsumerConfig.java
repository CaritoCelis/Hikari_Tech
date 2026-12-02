package cl.duoc.pedidos360_backend.productos.kafka;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuración del consumidor Kafka para ms-productos.
 *
 * Define la política de reintentos y manejo de errores:
 *   - Hasta 3 reintentos con 2 segundos de espera entre cada uno.
 *   - Si los 3 reintentos fallan, el mensaje se envía automáticamente al
 *     Dead-Letter Topic (DLT) correspondiente: <topico>.DLT
 *     Ejemplo: productos-eventos → productos-eventos.DLT
 *   - ErrorHandlingDeserializer evita que un payload malformado
 *     bloquee todo el consumer group.
 *
 * Esta configuración garantiza que mensajes defectuosos o inesperados
 * no interrumpan el funcionamiento del sistema y queden trazables en el DLT.
 */
@Configuration
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    @Value("${spring.kafka.bootstrap-servers:localhost:9092,localhost:9093,localhost:9094}")
    private String bootstrapServers;

    @Value("${spring.kafka.consumer.group-id:ms-productos-group}")
    private String groupId;

    // ── KafkaTemplate dedicado al envío a DLT (usa String serializer genérico) ─

    @Bean(name = "dltKafkaTemplateProductos")
    public KafkaTemplate<String, Object> dltKafkaTemplateProductos() {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        props.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(props));
    }

    @Bean
    public ConsumerFactory<String, ProductoKafkaEventoDTO> consumerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);

        // ErrorHandlingDeserializer envuelve el JsonDeserializer:
        // si el JSON no puede deserializarse, entrega un valor null
        // en lugar de lanzar una excepción que bloquea el consumer.
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        props.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JsonDeserializer.class.getName());
        props.put(JsonDeserializer.VALUE_DEFAULT_TYPE, ProductoKafkaEventoDTO.class.getName());
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "cl.duoc.pedidos360_backend.*");
        props.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, false);

        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, ProductoKafkaEventoDTO>
    kafkaListenerContainerFactory(ConsumerFactory<String, ProductoKafkaEventoDTO> consumerFactory,
                                  KafkaTemplate<String, Object> dltKafkaTemplateProductos) {

        ConcurrentKafkaListenerContainerFactory<String, ProductoKafkaEventoDTO> factory =
                new ConcurrentKafkaListenerContainerFactory<>();

        factory.setConsumerFactory(consumerFactory);

        // ACK manual: el mensaje solo se confirma si la lógica de negocio lo procesa correctamente.
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);

        // DeadLetterPublishingRecoverer: tras agotar los reintentos, publica el mensaje
        // en <topico>.DLT con cabeceras de excepción para diagnóstico posterior.
        // Ejemplo: productos-eventos → productos-eventos.DLT
        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(dltKafkaTemplateProductos);

        // Política de reintentos:
        //   - FixedBackOff(2000, 3) → 3 reintentos cada 2 segundos.
        //   - Tras el 3er intento fallido, el recoverer enruta al DLT.
        FixedBackOff backOff = new FixedBackOff(2000L, 3L);
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);

        // No reintentar errores de deserialización (el payload está malformado,
        // reintentar no lo va a corregir): va directo al DLT.
        errorHandler.addNotRetryableExceptions(
                org.springframework.kafka.support.serializer.DeserializationException.class
        );

        factory.setCommonErrorHandler(errorHandler);

        return factory;
    }
}
