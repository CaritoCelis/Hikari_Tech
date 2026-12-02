package cl.duoc.pedidos360_backend.pedidos.kafka;

import java.time.LocalDateTime;

/**
 * DTO que viaja como mensaje Kafka en los tópicos pedidos-eventos y pedidos-auditoria.
 *
 * Contiene la información mínima necesaria para que los consumidores
 * puedan procesar el evento sin necesidad de consultar la base de datos.
 * Se serializa a JSON mediante JsonSerializer de Spring Kafka.
 */
public class PedidoKafkaEventoDTO {

    private Long pedidoId;
    private String clienteId;
    private String clienteEmail;   // email del cliente, extraído del JWT Cognito
    private String estado;         // estado actual del pedido
    private String estadoAnterior; // estado previo (null si es creación)
    private LocalDateTime fecha;
    private String tipoEvento;     // "PEDIDO_CREADO" | "ESTADO_ACTUALIZADO" | "PEDIDO_CANCELADO"
    private Double total;

    public PedidoKafkaEventoDTO() {
    }

    public PedidoKafkaEventoDTO(Long pedidoId, String clienteId, String clienteEmail,
                                String estado, String estadoAnterior, LocalDateTime fecha,
                                String tipoEvento, Double total) {
        this.pedidoId       = pedidoId;
        this.clienteId      = clienteId;
        this.clienteEmail   = clienteEmail;
        this.estado         = estado;
        this.estadoAnterior = estadoAnterior;
        this.fecha          = fecha;
        this.tipoEvento     = tipoEvento;
        this.total          = total;
    }

    public Long getPedidoId()                  { return pedidoId; }
    public void setPedidoId(Long v)            { this.pedidoId = v; }

    public String getClienteId()               { return clienteId; }
    public void setClienteId(String v)         { this.clienteId = v; }

    public String getClienteEmail()            { return clienteEmail; }
    public void setClienteEmail(String v)      { this.clienteEmail = v; }

    public String getEstado()                  { return estado; }
    public void setEstado(String v)            { this.estado = v; }

    public String getEstadoAnterior()          { return estadoAnterior; }
    public void setEstadoAnterior(String v)    { this.estadoAnterior = v; }

    public LocalDateTime getFecha()            { return fecha; }
    public void setFecha(LocalDateTime v)      { this.fecha = v; }

    public String getTipoEvento()              { return tipoEvento; }
    public void setTipoEvento(String v)        { this.tipoEvento = v; }

    public Double getTotal()                   { return total; }
    public void setTotal(Double v)             { this.total = v; }
}
