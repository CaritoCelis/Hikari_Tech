package cl.duoc.pedidos360_backend.pedidos.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Productor Kafka de eventos de pedidos.
 *
 * Publica en dos tópicos:
 *   - pedidos-eventos    → cuando se crea o actualiza un pedido
 *   - pedidos-auditoria  → registro de cambio de estado para auditoría
 *
 * La clave del mensaje es el pedidoId como String, lo que garantiza que
 * todos los eventos del mismo pedido van a la misma partición (orden garantizado).
 */
@Service
public class PedidoKafkaProducer {

    private static final Logger log = LoggerFactory.getLogger(PedidoKafkaProducer.class);

    private final KafkaTemplate<String, PedidoKafkaEventoDTO> kafkaTemplate;

    @Value("${app.kafka.topics.pedidos-eventos:pedidos-eventos}")
    private String topicPedidosEventos;

    @Value("${app.kafka.topics.pedidos-auditoria:pedidos-auditoria}")
    private String topicPedidosAuditoria;

    public PedidoKafkaProducer(KafkaTemplate<String, PedidoKafkaEventoDTO> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Publica un evento de pedido creado en el tópico pedidos-eventos.
     * La clave de particionado es el pedidoId para garantizar orden por pedido.
     */
    public void publicarPedidoCreado(PedidoKafkaEventoDTO evento) {
        String key = String.valueOf(evento.getPedidoId());
        log.info("[KAFKA-PRODUCER] Publicando PEDIDO_CREADO → tópico={} key={}", topicPedidosEventos, key);

        CompletableFuture<SendResult<String, PedidoKafkaEventoDTO>> future =
                kafkaTemplate.send(topicPedidosEventos, key, evento);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("[KAFKA-PRODUCER] PEDIDO_CREADO enviado OK → partición={} offset={}",
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } else {
                log.error("[KAFKA-PRODUCER] Error al publicar PEDIDO_CREADO pedidoId={}: {}",
                        evento.getPedidoId(), ex.getMessage(), ex);
            }
        });
    }

    /**
     * Publica un evento de cambio de estado en el tópico pedidos-eventos.
     */
    public void publicarEstadoActualizado(PedidoKafkaEventoDTO evento) {
        String key = String.valueOf(evento.getPedidoId());
        log.info("[KAFKA-PRODUCER] Publicando ESTADO_ACTUALIZADO → tópico={} key={} estado={}",
                topicPedidosEventos, key, evento.getEstado());

        CompletableFuture<SendResult<String, PedidoKafkaEventoDTO>> future =
                kafkaTemplate.send(topicPedidosEventos, key, evento);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("[KAFKA-PRODUCER] ESTADO_ACTUALIZADO enviado OK → partición={} offset={}",
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } else {
                log.error("[KAFKA-PRODUCER] Error al publicar ESTADO_ACTUALIZADO pedidoId={}: {}",
                        evento.getPedidoId(), ex.getMessage(), ex);
            }
        });
    }

    /**
     * Publica un evento de auditoría en el tópico pedidos-auditoria.
     * Este tópico tiene retención extendida (30 días) para cumplir requisitos de auditoría.
     */
    public void publicarAuditoria(PedidoKafkaEventoDTO evento) {
        String key = String.valueOf(evento.getPedidoId());
        log.info("[KAFKA-PRODUCER] Publicando AUDITORIA → tópico={} key={} tipoEvento={}",
                topicPedidosAuditoria, key, evento.getTipoEvento());

        CompletableFuture<SendResult<String, PedidoKafkaEventoDTO>> future =
                kafkaTemplate.send(topicPedidosAuditoria, key, evento);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("[KAFKA-PRODUCER] AUDITORIA enviada OK → partición={} offset={}",
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } else {
                log.error("[KAFKA-PRODUCER] Error al publicar AUDITORIA pedidoId={}: {}",
                        evento.getPedidoId(), ex.getMessage(), ex);
            }
        });
    }
}
