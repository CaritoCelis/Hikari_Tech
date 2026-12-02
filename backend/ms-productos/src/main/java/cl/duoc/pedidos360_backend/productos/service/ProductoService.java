package cl.duoc.pedidos360_backend.productos.service;

import cl.duoc.pedidos360_backend.productos.entity.Producto;
import cl.duoc.pedidos360_backend.productos.messaging.ProductoEventoDTO;
import cl.duoc.pedidos360_backend.productos.messaging.ProductoProducer;
import cl.duoc.pedidos360_backend.productos.kafka.ProductoKafkaEventoDTO;
import cl.duoc.pedidos360_backend.productos.kafka.ProductoKafkaProducer;
import cl.duoc.pedidos360_backend.productos.repository.ProductoRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Lógica de negocio de productos.
 *
 * Publica eventos en RabbitMQ y Kafka tras operaciones exitosas.
 * RabbitMQ maneja notificaciones de inventario y log en tiempo real.
 * Kafka maneja streaming persistente con retención configurable para analítica.
 */
@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final ProductoProducer productoProducer;
    private final ProductoKafkaProducer productoKafkaProducer;

    public ProductoService(ProductoRepository productoRepository,
                           ProductoProducer productoProducer,
                           ProductoKafkaProducer productoKafkaProducer) {
        this.productoRepository   = productoRepository;
        this.productoProducer     = productoProducer;
        this.productoKafkaProducer = productoKafkaProducer;
    }

    public List<Producto> listar() {
        return productoRepository.findAll();
    }

    public List<Producto> listarPorCategoria(String categoria) {
        return productoRepository.findByCategoriaIgnoreCase(categoria);
    }

    public List<String> listarCategorias() {
        return productoRepository.findDistinctCategorias();
    }

    public Optional<Producto> buscarPorId(Long id) {
        return productoRepository.findById(id);
    }

    public Producto crear(Producto producto) {
        Producto guardado = productoRepository.save(producto);

        // Publicar evento en RabbitMQ: inventario + log
        productoProducer.publicarProductoCreado(new ProductoEventoDTO(
                guardado.getId(),
                guardado.getNombre(),
                guardado.getPrecio(),
                guardado.getStock(),
                "PRODUCTO_CREADO"
        ));

        // Publicar evento en Kafka: streaming persistente
        ProductoKafkaEventoDTO kafkaEvento = new ProductoKafkaEventoDTO(
                guardado.getId(),
                guardado.getNombre(),
                null,
                guardado.getPrecio() != null ? guardado.getPrecio().doubleValue() : 0.0,
                guardado.getStock(),
                null,
                guardado.getCategoria(),
                LocalDateTime.now(),
                "PRODUCTO_CREADO"
        );
        productoKafkaProducer.publicarProductoCreado(kafkaEvento);
        productoKafkaProducer.publicarCambioStock(kafkaEvento);

        return guardado;
    }

    public Optional<Producto> descontarStock(Long id, int cantidad) {
        return productoRepository.findById(id).map(producto -> {
            if (producto.getStock() < cantidad) {
                throw new IllegalArgumentException(
                    "Stock insuficiente para '" + producto.getNombre() + "'. Disponible: " + producto.getStock());
            }
            int stockAnterior = producto.getStock();
            producto.setStock(producto.getStock() - cantidad);
            Producto guardado = productoRepository.save(producto);

            // Publicar cambio de stock en Kafka (tópico productos-inventario con compaction)
            productoKafkaProducer.publicarCambioStock(new ProductoKafkaEventoDTO(
                    guardado.getId(),
                    guardado.getNombre(),
                    guardado.getCategoria(),
                    guardado.getPrecio() != null ? guardado.getPrecio().doubleValue() : 0.0,
                    guardado.getStock(),
                    stockAnterior,
                    guardado.getCategoria(),
                    LocalDateTime.now(),
                    "STOCK_ACTUALIZADO"
            ));

            return guardado;
        });
    }

    public Optional<Producto> actualizar(Long id, Producto datos) {
        return productoRepository.findById(id).map(producto -> {
            producto.setNombre(datos.getNombre());
            producto.setDescripcion(datos.getDescripcion());
            producto.setPrecio(datos.getPrecio());
            producto.setStock(datos.getStock());
            Producto guardado = productoRepository.save(producto);

            // Publicar evento en RabbitMQ: solo log (patrón producto.#)
            productoProducer.publicarProductoActualizado(new ProductoEventoDTO(
                    guardado.getId(),
                    guardado.getNombre(),
                    guardado.getPrecio(),
                    guardado.getStock(),
                    "PRODUCTO_ACTUALIZADO"
            ));

            // Publicar evento en Kafka
            productoKafkaProducer.publicarProductoActualizado(new ProductoKafkaEventoDTO(
                    guardado.getId(),
                    guardado.getNombre(),
                    null,
                    guardado.getPrecio() != null ? guardado.getPrecio().doubleValue() : 0.0,
                    guardado.getStock(),
                    datos.getStock(),
                    guardado.getCategoria(),
                    LocalDateTime.now(),
                    "PRODUCTO_ACTUALIZADO"
            ));

            return guardado;
        });
    }

    public boolean eliminar(Long id) {
        return productoRepository.findById(id).map(producto -> {
            productoRepository.deleteById(id);

            // Publicar evento en RabbitMQ: solo log (patrón producto.#)
            productoProducer.publicarProductoEliminado(new ProductoEventoDTO(
                    producto.getId(),
                    producto.getNombre(),
                    producto.getPrecio(),
                    producto.getStock(),
                    "PRODUCTO_ELIMINADO"
            ));

            // Publicar evento en Kafka
            productoKafkaProducer.publicarProductoEliminado(new ProductoKafkaEventoDTO(
                    producto.getId(),
                    producto.getNombre(),
                    null,
                    producto.getPrecio() != null ? producto.getPrecio().doubleValue() : 0.0,
                    producto.getStock(),
                    null,
                    producto.getCategoria(),
                    LocalDateTime.now(),
                    "PRODUCTO_ELIMINADO"
            ));

            return true;
        }).orElse(false);
    }
}
