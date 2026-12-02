package cl.duoc.pedidos360_backend.kafkaadmin.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

/**
 * DTO para crear o actualizar un tópico Kafka.
 */
public class TopicRequestDTO {

    @NotBlank(message = "El nombre del tópico es obligatorio")
    private String nombre;

    @NotNull(message = "El número de particiones es obligatorio")
    @Min(value = 1, message = "Se requiere al menos 1 partición")
    private Integer particiones;

    @NotNull(message = "El factor de replicación es obligatorio")
    @Min(value = 1, message = "Se requiere al menos 1 réplica")
    private Short factorReplicacion;

    /** Configuraciones adicionales: retention.ms, cleanup.policy, etc. */
    private Map<String, String> configuraciones;

    public TopicRequestDTO() {
    }

    public TopicRequestDTO(String nombre, Integer particiones, Short factorReplicacion,
                           Map<String, String> configuraciones) {
        this.nombre              = nombre;
        this.particiones         = particiones;
        this.factorReplicacion   = factorReplicacion;
        this.configuraciones     = configuraciones;
    }

    public String getNombre()                        { return nombre; }
    public void setNombre(String v)                  { this.nombre = v; }

    public Integer getParticiones()                  { return particiones; }
    public void setParticiones(Integer v)            { this.particiones = v; }

    public Short getFactorReplicacion()              { return factorReplicacion; }
    public void setFactorReplicacion(Short v)        { this.factorReplicacion = v; }

    public Map<String, String> getConfiguraciones()  { return configuraciones; }
    public void setConfiguraciones(Map<String, String> v) { this.configuraciones = v; }
}
