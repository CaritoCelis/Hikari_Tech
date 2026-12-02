package cl.duoc.pedidos360_backend.kafkaadmin.dto;

/**
 * DTO de respuesta con información de un consumer group Kafka.
 */
public class ConsumerGroupInfoDTO {

    private String groupId;
    private String estado;      // Stable, Empty, Dead, PreparingRebalance, etc.
    private int    miembros;
    private String protocolo;

    public ConsumerGroupInfoDTO() {
    }

    public ConsumerGroupInfoDTO(String groupId, String estado, int miembros, String protocolo) {
        this.groupId   = groupId;
        this.estado    = estado;
        this.miembros  = miembros;
        this.protocolo = protocolo;
    }

    public String getGroupId()         { return groupId; }
    public void setGroupId(String v)   { this.groupId = v; }

    public String getEstado()          { return estado; }
    public void setEstado(String v)    { this.estado = v; }

    public int getMiembros()           { return miembros; }
    public void setMiembros(int v)     { this.miembros = v; }

    public String getProtocolo()       { return protocolo; }
    public void setProtocolo(String v) { this.protocolo = v; }
}
