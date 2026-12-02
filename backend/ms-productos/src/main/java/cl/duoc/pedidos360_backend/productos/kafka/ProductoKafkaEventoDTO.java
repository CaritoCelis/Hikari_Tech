package cl.duoc.pedidos360_backend.productos.kafka;

import java.time.LocalDateTime;

/**
 * DTO que viaja como mensaje Kafka en los tópicos productos-eventos y productos-inventario.
 *
 * Se serializa a JSON mediante JsonSerializer de Spring Kafka.
 * Contiene datos suficientes para que consumidores externos procesen
 * el evento sin tener que consultar la base de datos de productos.
 */
public class ProductoKafkaEventoDTO {

    private Long productoId;
    private String nombre;
    private String sku;
    private Double precio;
    private Integer stock;           // stock actual tras el evento
    private Integer stockAnterior;   // stock previo (null si no aplica)
    private String categoria;
    private LocalDateTime fecha;
    private String tipoEvento;       // "PRODUCTO_CREADO" | "PRODUCTO_ACTUALIZADO"
                                     // | "PRODUCTO_ELIMINADO" | "STOCK_ACTUALIZADO"

    public ProductoKafkaEventoDTO() {
    }

    public ProductoKafkaEventoDTO(Long productoId, String nombre, String sku,
                                  Double precio, Integer stock, Integer stockAnterior,
                                  String categoria, LocalDateTime fecha, String tipoEvento) {
        this.productoId     = productoId;
        this.nombre         = nombre;
        this.sku            = sku;
        this.precio         = precio;
        this.stock          = stock;
        this.stockAnterior  = stockAnterior;
        this.categoria      = categoria;
        this.fecha          = fecha;
        this.tipoEvento     = tipoEvento;
    }

    public Long getProductoId()               { return productoId; }
    public void setProductoId(Long v)         { this.productoId = v; }

    public String getNombre()                 { return nombre; }
    public void setNombre(String v)           { this.nombre = v; }

    public String getSku()                    { return sku; }
    public void setSku(String v)              { this.sku = v; }

    public Double getPrecio()                 { return precio; }
    public void setPrecio(Double v)           { this.precio = v; }

    public Integer getStock()                 { return stock; }
    public void setStock(Integer v)           { this.stock = v; }

    public Integer getStockAnterior()         { return stockAnterior; }
    public void setStockAnterior(Integer v)   { this.stockAnterior = v; }

    public String getCategoria()              { return categoria; }
    public void setCategoria(String v)        { this.categoria = v; }

    public LocalDateTime getFecha()           { return fecha; }
    public void setFecha(LocalDateTime v)     { this.fecha = v; }

    public String getTipoEvento()             { return tipoEvento; }
    public void setTipoEvento(String v)       { this.tipoEvento = v; }
}
