package cl.duoc.pedidos360_backend.productos.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Productor Kafka de eventos de productos.
 *
 * Publica en dos tópicos:
 *   - productos-eventos    → cuando se crea, actualiza o elimina un producto
 *   - productos-inventario → cuando cambia el stock de un producto
 *
 * La clave del mensaje es el productoId como String para garantizar
 * que todos los eventos del mismo producto van a la misma partición.
 */
@Service
public class ProductoKafkaProducer {

    private static final Logger log = LoggerFactory.getLogger(ProductoKafkaProducer.class);

    private final KafkaTemplate<String, ProductoKafkaEventoDTO> kafkaTemplate;

    @Value("${app.kafka.topics.productos-eventos:productos-eventos}")
    private String topicProductosEventos;

    @Value("${app.kafka.topics.productos-inventario:productos-inventario}")
    private String topicProductosInventario;

    public ProductoKafkaProducer(KafkaTemplate<String, ProductoKafkaEventoDTO> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Publica un evento cuando se crea un nuevo producto.
     */
    public void publicarProductoCreado(ProductoKafkaEventoDTO evento) {
        publicar(topicProductosEventos, evento, "PRODUCTO_CREADO");
    }

    /**
     * Publica un evento cuando se actualiza un producto.
     */
    public void publicarProductoActualizado(ProductoKafkaEventoDTO evento) {
        publicar(topicProductosEventos, evento, "PRODUCTO_ACTUALIZADO");
    }

    /**
     * Publica un evento cuando se elimina un producto.
     */
    public void publicarProductoEliminado(ProductoKafkaEventoDTO evento) {
        publicar(topicProductosEventos, evento, "PRODUCTO_ELIMINADO");
    }

    /**
     * Publica un evento de cambio de stock en el tópico de inventario.
     * Este tópico usa cleanup.policy=compact para conservar siempre
     * el último estado de stock por productoId.
     */
    public void publicarCambioStock(ProductoKafkaEventoDTO evento) {
        publicar(topicProductosInventario, evento, "STOCK_ACTUALIZADO");
    }

    // ── Método interno de publicación ─────────────────────────────────────────

    private void publicar(String topico, ProductoKafkaEventoDTO evento, String logTipoEvento) {
        String key = String.valueOf(evento.getProductoId());
        log.info("[KAFKA-PRODUCER] Publicando {} → tópico={} key={}", logTipoEvento, topico, key);

        CompletableFuture<SendResult<String, ProductoKafkaEventoDTO>> future =
                kafkaTemplate.send(topico, key, evento);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("[KAFKA-PRODUCER] {} enviado OK → partición={} offset={}",
                        logTipoEvento,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } else {
                log.error("[KAFKA-PRODUCER] Error al publicar {} productoId={}: {}",
                        logTipoEvento, evento.getProductoId(), ex.getMessage(), ex);
            }
        });
    }
}
