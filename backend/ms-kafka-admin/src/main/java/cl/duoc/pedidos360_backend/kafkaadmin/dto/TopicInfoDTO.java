package cl.duoc.pedidos360_backend.kafkaadmin.dto;

import java.util.Map;

/**
 * DTO de respuesta con información de un tópico Kafka.
 */
public class TopicInfoDTO {

    private String nombre;
    private int particiones;
    private int factorReplicacion;
    private boolean interno;
    private Map<String, String> configuraciones;

    public TopicInfoDTO() {
    }

    public TopicInfoDTO(String nombre, int particiones, int factorReplicacion,
                        boolean interno, Map<String, String> configuraciones) {
        this.nombre             = nombre;
        this.particiones        = particiones;
        this.factorReplicacion  = factorReplicacion;
        this.interno            = interno;
        this.configuraciones    = configuraciones;
    }

    public String getNombre()                        { return nombre; }
    public void setNombre(String v)                  { this.nombre = v; }

    public int getParticiones()                      { return particiones; }
    public void setParticiones(int v)                { this.particiones = v; }

    public int getFactorReplicacion()                { return factorReplicacion; }
    public void setFactorReplicacion(int v)          { this.factorReplicacion = v; }

    public boolean isInterno()                       { return interno; }
    public void setInterno(boolean v)                { this.interno = v; }

    public Map<String, String> getConfiguraciones()  { return configuraciones; }
    public void setConfiguraciones(Map<String, String> v) { this.configuraciones = v; }
}
