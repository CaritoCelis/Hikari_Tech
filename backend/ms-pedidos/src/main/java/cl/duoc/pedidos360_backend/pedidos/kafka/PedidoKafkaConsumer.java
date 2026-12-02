package cl.duoc.pedidos360_backend.pedidos.kafka;

import cl.duoc.pedidos360_backend.pedidos.entity.EstadoPedido;
import cl.duoc.pedidos360_backend.pedidos.entity.Pedido;
import cl.duoc.pedidos360_backend.pedidos.repository.PedidoRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Consumidor Kafka de eventos de pedidos.
 *
 * Escucha los tópicos del dominio y aplica cambios reales en la base de datos:
 *   - PEDIDO_CREADO       → confirma que el pedido existe y está en PENDIENTE
 *   - ESTADO_ACTUALIZADO  → actualiza el estado del pedido en BD
 *   - PEDIDO_CANCELADO    → fuerza el estado CANCELADO en BD
 *
 * La lógica de negocio está separada de la infraestructura de mensajería.
 * El ACK manual garantiza que el mensaje no se marque como procesado
 * si ocurre un error; en ese caso el DefaultErrorHandler reintenta y,
 * tras 3 fallos, lo envía al Dead-Letter Topic (pedidos-eventos.DLT).
 *
 * Consumer group: ms-pedidos-group
 */
@Service
public class PedidoKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(PedidoKafkaConsumer.class);

    private final PedidoRepository pedidoRepository;

    public PedidoKafkaConsumer(PedidoRepository pedidoRepository) {
        this.pedidoRepository = pedidoRepository;
    }

    /**
     * Consume eventos del tópico pedidos-eventos.
     * Procesa creación y actualización de pedidos en tiempo real
     * aplicando cambios de estado directamente en la base de datos.
     */
    @KafkaListener(
            topics = "${app.kafka.topics.pedidos-eventos:pedidos-eventos}",
            groupId = "${spring.kafka.consumer.group-id:ms-pedidos-group}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumirEventoPedido(ConsumerRecord<String, PedidoKafkaEventoDTO> record,
                                     Acknowledgment acknowledgment) {
        PedidoKafkaEventoDTO evento = record.value();
        log.info("[KAFKA-CONSUMER] Recibido evento → tópico={} partición={} offset={} key={} tipo={}",
                record.topic(), record.partition(), record.offset(), record.key(),
                evento != null ? evento.getTipoEvento() : "null");

        try {
            if (evento == null) {
                log.warn("[KAFKA-CONSUMER] Payload nulo en tópico={}. Se descarta.", record.topic());
                acknowledgment.acknowledge();
                return;
            }

            procesarEventoPedido(evento);
            acknowledgment.acknowledge();
            log.info("[KAFKA-CONSUMER] Evento procesado OK → pedidoId={} tipo={}",
                    evento.getPedidoId(), evento.getTipoEvento());

        } catch (Exception ex) {
            log.error("[KAFKA-CONSUMER] Error al procesar evento pedidoId={}: {}",
                    evento != null ? evento.getPedidoId() : "?", ex.getMessage(), ex);
            // Sin acknowledge → reintentado por el error handler; tras 3 fallos → DLT
            throw ex;
        }
    }

    /**
     * Consume eventos del tópico pedidos-auditoria.
     * Registra cada cambio de estado con contexto completo para auditoría.
     * Este tópico tiene retención de 30 días.
     */
    @KafkaListener(
            topics = "${app.kafka.topics.pedidos-auditoria:pedidos-auditoria}",
            groupId = "${spring.kafka.consumer.group-id:ms-pedidos-group}-auditoria",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumirAuditoria(ConsumerRecord<String, PedidoKafkaEventoDTO> record,
                                  Acknowledgment acknowledgment) {
        PedidoKafkaEventoDTO evento = record.value();
        log.info("[KAFKA-CONSUMER] Recibido evento AUDITORÍA → tópico={} partición={} offset={} key={}",
                record.topic(), record.partition(), record.offset(), record.key());

        try {
            if (evento == null) {
                log.warn("[KAFKA-CONSUMER] Payload nulo en tópico de auditoría. Se descarta.");
                acknowledgment.acknowledge();
                return;
            }

            registrarAuditoria(evento);
            acknowledgment.acknowledge();
            log.info("[KAFKA-CONSUMER] Auditoría registrada → pedidoId={} estadoAnterior={} estadoNuevo={}",
                    evento.getPedidoId(), evento.getEstadoAnterior(), evento.getEstado());

        } catch (Exception ex) {
            log.error("[KAFKA-CONSUMER] Error al registrar auditoría pedidoId={}: {}",
                    evento != null ? evento.getPedidoId() : "?", ex.getMessage(), ex);
            throw ex;
        }
    }

    // ── Lógica de negocio separada de la infraestructura ─────────────────────

    private void procesarEventoPedido(PedidoKafkaEventoDTO evento) {
        switch (evento.getTipoEvento()) {

            case "PEDIDO_CREADO" -> {
                // Verificar que el pedido ya fue persistido por el servicio REST.
                // Si no existe (posible carrera), se omite sin error.
                Optional<Pedido> pedidoOpt = pedidoRepository.findById(evento.getPedidoId());
                if (pedidoOpt.isPresent()) {
                    log.info("[KAFKA-CONSUMER] PEDIDO_CREADO confirmado en BD: pedidoId={} cliente={} total={}",
                            evento.getPedidoId(), evento.getClienteId(), evento.getTotal());
                } else {
                    log.warn("[KAFKA-CONSUMER] PEDIDO_CREADO recibido pero pedidoId={} no encontrado en BD (posible delay). Se omite.",
                            evento.getPedidoId());
                }
            }

            case "ESTADO_ACTUALIZADO" -> {
                // Actualizar el estado del pedido en BD para mantener sincronía
                // entre el estado publicado en Kafka y el estado persistido.
                Pedido pedido = pedidoRepository.findById(evento.getPedidoId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Pedido no encontrado para actualizar estado: id=" + evento.getPedidoId()));
                try {
                    EstadoPedido nuevoEstado = EstadoPedido.valueOf(evento.getEstado());
                    EstadoPedido estadoActual = pedido.getEstado();
                    if (!estadoActual.equals(nuevoEstado)) {
                        pedido.setEstado(nuevoEstado);
                        pedidoRepository.save(pedido);
                        log.info("[KAFKA-CONSUMER] Estado actualizado en BD: pedidoId={} {} → {}",
                                evento.getPedidoId(), evento.getEstadoAnterior(), nuevoEstado);
                    } else {
                        log.info("[KAFKA-CONSUMER] Estado ya es {} para pedidoId={}, no se actualiza.",
                                nuevoEstado, evento.getPedidoId());
                    }
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException(
                            "Estado inválido recibido en evento Kafka: '" + evento.getEstado() + "'", e);
                }
            }

            case "PEDIDO_CANCELADO" -> {
                // Forzar estado CANCELADO independientemente del estado actual.
                Pedido pedido = pedidoRepository.findById(evento.getPedidoId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Pedido no encontrado para cancelar: id=" + evento.getPedidoId()));
                if (!EstadoPedido.CANCELADO.equals(pedido.getEstado())) {
                    pedido.setEstado(EstadoPedido.CANCELADO);
                    pedidoRepository.save(pedido);
                    log.info("[KAFKA-CONSUMER] Pedido cancelado en BD: pedidoId={}",
                            evento.getPedidoId());
                } else {
                    log.info("[KAFKA-CONSUMER] Pedido ya estaba CANCELADO: pedidoId={}", evento.getPedidoId());
                }
            }

            default ->
                log.warn("[KAFKA-CONSUMER] Tipo de evento desconocido: {}", evento.getTipoEvento());
        }
    }

    private void registrarAuditoria(PedidoKafkaEventoDTO evento) {
        // Registro estructurado de auditoría con todos los datos del evento.
        // En producción este log se centraliza en CloudWatch / ELK.
        log.info("[KAFKA-CONSUMER][AUDITORIA] pedidoId={} clienteId={} clienteEmail={} " +
                        "tipoEvento={} estadoAnterior={} estadoNuevo={} total={} fecha={}",
                evento.getPedidoId(),
                evento.getClienteId(),
                evento.getClienteEmail(),
                evento.getTipoEvento(),
                evento.getEstadoAnterior(),
                evento.getEstado(),
                evento.getTotal(),
                evento.getFecha());
    }
}
