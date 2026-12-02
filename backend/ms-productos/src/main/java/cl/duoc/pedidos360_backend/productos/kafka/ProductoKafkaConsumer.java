package cl.duoc.pedidos360_backend.productos.kafka;

import cl.duoc.pedidos360_backend.productos.entity.Producto;
import cl.duoc.pedidos360_backend.productos.repository.ProductoRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Consumidor Kafka de eventos de productos.
 *
 * Escucha los tópicos del dominio de productos y aplica cambios reales
 * en la base de datos:
 *   - PRODUCTO_CREADO      → confirma existencia del producto en BD
 *   - PRODUCTO_ACTUALIZADO → sincroniza nombre/precio/categoría desde evento
 *   - PRODUCTO_ELIMINADO   → verifica eliminación en BD
 *   - STOCK_ACTUALIZADO    → actualiza el stock del producto en BD
 *
 * La lógica de negocio está separada de la infraestructura de mensajería.
 * El ACK manual garantiza que el mensaje no se marque como procesado
 * si ocurre un error; en ese caso el DefaultErrorHandler reintenta y,
 * tras 3 fallos, lo envía al Dead-Letter Topic (productos-eventos.DLT).
 *
 * Consumer group: ms-productos-group
 *   Las 3 particiones de cada tópico se distribuyen entre las instancias
 *   del grupo, permitiendo escalabilidad horizontal y balanceo de carga.
 */
@Service
public class ProductoKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(ProductoKafkaConsumer.class);

    private final ProductoRepository productoRepository;

    public ProductoKafkaConsumer(ProductoRepository productoRepository) {
        this.productoRepository = productoRepository;
    }

    /**
     * Consume eventos del tópico productos-eventos.
     * Procesa creación, actualización y eliminación de productos.
     */
    @KafkaListener(
            topics = "${app.kafka.topics.productos-eventos:productos-eventos}",
            groupId = "${spring.kafka.consumer.group-id:ms-productos-group}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumirEventoProducto(ConsumerRecord<String, ProductoKafkaEventoDTO> record,
                                       Acknowledgment acknowledgment) {
        ProductoKafkaEventoDTO evento = record.value();
        log.info("[KAFKA-CONSUMER] Recibido evento → tópico={} partición={} offset={} key={} tipo={}",
                record.topic(), record.partition(), record.offset(), record.key(),
                evento != null ? evento.getTipoEvento() : "null");

        try {
            if (evento == null) {
                log.warn("[KAFKA-CONSUMER] Payload nulo en tópico={}. Se descarta.", record.topic());
                acknowledgment.acknowledge();
                return;
            }

            procesarEventoProducto(evento);
            acknowledgment.acknowledge();
            log.info("[KAFKA-CONSUMER] Evento procesado OK → productoId={} tipo={}",
                    evento.getProductoId(), evento.getTipoEvento());

        } catch (Exception ex) {
            log.error("[KAFKA-CONSUMER] Error al procesar evento productoId={}: {}",
                    evento != null ? evento.getProductoId() : "?", ex.getMessage(), ex);
            // Sin acknowledge → reintentado por el error handler; tras 3 fallos → DLT
            throw ex;
        }
    }

    /**
     * Consume eventos del tópico productos-inventario.
     * Actualiza el stock del producto en BD con el valor recibido en el evento.
     * El tópico usa cleanup.policy=compact, conservando el último estado por productoId.
     */
    @KafkaListener(
            topics = "${app.kafka.topics.productos-inventario:productos-inventario}",
            groupId = "${spring.kafka.consumer.group-id:ms-productos-group}-inventario",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumirCambioInventario(ConsumerRecord<String, ProductoKafkaEventoDTO> record,
                                         Acknowledgment acknowledgment) {
        ProductoKafkaEventoDTO evento = record.value();
        log.info("[KAFKA-CONSUMER] Recibido cambio INVENTARIO → tópico={} partición={} offset={} key={}",
                record.topic(), record.partition(), record.offset(), record.key());

        try {
            if (evento == null) {
                log.warn("[KAFKA-CONSUMER] Payload nulo en tópico de inventario. Se descarta.");
                acknowledgment.acknowledge();
                return;
            }

            actualizarInventario(evento);
            acknowledgment.acknowledge();
            log.info("[KAFKA-CONSUMER] Inventario actualizado → productoId={} stockAnterior={} stockActual={}",
                    evento.getProductoId(), evento.getStockAnterior(), evento.getStock());

        } catch (Exception ex) {
            log.error("[KAFKA-CONSUMER] Error al actualizar inventario productoId={}: {}",
                    evento != null ? evento.getProductoId() : "?", ex.getMessage(), ex);
            throw ex;
        }
    }

    // ── Lógica de negocio separada de la infraestructura ─────────────────────

    private void procesarEventoProducto(ProductoKafkaEventoDTO evento) {
        switch (evento.getTipoEvento()) {

            case "PRODUCTO_CREADO" -> {
                // Confirmar que el producto ya fue persistido por el servicio REST.
                Optional<Producto> opt = productoRepository.findById(evento.getProductoId());
                if (opt.isPresent()) {
                    log.info("[KAFKA-CONSUMER] PRODUCTO_CREADO confirmado en BD: id={} sku={} nombre={} precio={}",
                            evento.getProductoId(), evento.getSku(), evento.getNombre(), evento.getPrecio());
                } else {
                    log.warn("[KAFKA-CONSUMER] PRODUCTO_CREADO recibido pero productoId={} no encontrado en BD (posible delay). Se omite.",
                            evento.getProductoId());
                }
            }

            case "PRODUCTO_ACTUALIZADO" -> {
                // Sincronizar nombre, precio y categoría desde el evento Kafka
                // para mantener consistencia si existe otro consumidor externo.
                Producto producto = productoRepository.findById(evento.getProductoId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Producto no encontrado para actualizar: id=" + evento.getProductoId()));

                boolean cambio = false;
                if (evento.getNombre() != null && !evento.getNombre().equals(producto.getNombre())) {
                    producto.setNombre(evento.getNombre());
                    cambio = true;
                }
                if (evento.getPrecio() != null) {
                    java.math.BigDecimal nuevoPrecio = java.math.BigDecimal.valueOf(evento.getPrecio());
                    if (producto.getPrecio().compareTo(nuevoPrecio) != 0) {
                        producto.setPrecio(nuevoPrecio);
                        cambio = true;
                    }
                }
                if (evento.getCategoria() != null && !evento.getCategoria().equals(producto.getCategoria())) {
                    producto.setCategoria(evento.getCategoria());
                    cambio = true;
                }
                if (cambio) {
                    productoRepository.save(producto);
                    log.info("[KAFKA-CONSUMER] PRODUCTO_ACTUALIZADO sincronizado en BD: id={} nombre={} precio={}",
                            producto.getId(), producto.getNombre(), producto.getPrecio());
                } else {
                    log.info("[KAFKA-CONSUMER] PRODUCTO_ACTUALIZADO sin cambios detectados: id={}", evento.getProductoId());
                }
            }

            case "PRODUCTO_ELIMINADO" -> {
                // Verificar que el producto ya no existe en BD.
                boolean existe = productoRepository.existsById(evento.getProductoId());
                if (!existe) {
                    log.info("[KAFKA-CONSUMER] PRODUCTO_ELIMINADO confirmado en BD: id={} sku={}",
                            evento.getProductoId(), evento.getSku());
                } else {
                    log.warn("[KAFKA-CONSUMER] PRODUCTO_ELIMINADO recibido pero productoId={} aún existe en BD. " +
                             "El servicio REST debió haberlo eliminado antes.", evento.getProductoId());
                }
            }

            default ->
                log.warn("[KAFKA-CONSUMER] Tipo de evento desconocido: {}", evento.getTipoEvento());
        }
    }

    private void actualizarInventario(ProductoKafkaEventoDTO evento) {
        if (evento.getStock() == null) {
            log.warn("[KAFKA-CONSUMER] Evento de inventario sin stock para productoId={}", evento.getProductoId());
            return;
        }

        Producto producto = productoRepository.findById(evento.getProductoId())
                .orElseThrow(() -> new IllegalStateException(
                        "Producto no encontrado para actualizar inventario: id=" + evento.getProductoId()));

        int stockActual = producto.getStock();
        int stockNuevo  = evento.getStock();

        if (stockActual != stockNuevo) {
            producto.setStock(stockNuevo);
            productoRepository.save(producto);
            log.info("[KAFKA-CONSUMER] INVENTARIO actualizado en BD: productoId={} sku={} " +
                     "stockAnterior={} stockNuevo={} fecha={}",
                    evento.getProductoId(),
                    evento.getSku(),
                    evento.getStockAnterior() != null ? evento.getStockAnterior() : stockActual,
                    stockNuevo,
                    evento.getFecha());
        } else {
            log.info("[KAFKA-CONSUMER] INVENTARIO sin cambio: productoId={} stock={} (ya actualizado)",
                    evento.getProductoId(), stockActual);
        }
    }
}
