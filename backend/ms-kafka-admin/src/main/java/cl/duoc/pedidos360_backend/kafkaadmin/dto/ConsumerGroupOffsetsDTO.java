package cl.duoc.pedidos360_backend.kafkaadmin.dto;

import java.util.List;

/**
 * DTO con offsets, lag y distribución de consumo de un consumer group.
 * Permite supervisar el estado real del procesamiento en tiempo real.
 */
public class ConsumerGroupOffsetsDTO {

    private String groupId;
    private long   lagTotal;        // suma de lag de todas las particiones
    private List<ParticionOffsetDTO> particiones;

    public ConsumerGroupOffsetsDTO() {
    }

    public ConsumerGroupOffsetsDTO(String groupId, long lagTotal, List<ParticionOffsetDTO> particiones) {
        this.groupId     = groupId;
        this.lagTotal    = lagTotal;
        this.particiones = particiones;
    }

    public String getGroupId()                          { return groupId; }
    public void setGroupId(String v)                    { this.groupId = v; }

    public long getLagTotal()                           { return lagTotal; }
    public void setLagTotal(long v)                     { this.lagTotal = v; }

    public List<ParticionOffsetDTO> getParticiones()    { return particiones; }
    public void setParticiones(List<ParticionOffsetDTO> v) { this.particiones = v; }

    // ── Clase interna para cada partición ────────────────────────────────────

    public static class ParticionOffsetDTO {

        private String topico;
        private int    particion;
        private long   offsetCommited;   // último offset confirmado por el consumer
        private long   offsetFin;        // último offset disponible en el tópico (LEO)
        private long   lag;              // offsetFin - offsetCommited

        public ParticionOffsetDTO() {
        }

        public ParticionOffsetDTO(String topico, int particion,
                                  long offsetCommited, long offsetFin, long lag) {
            this.topico          = topico;
            this.particion       = particion;
            this.offsetCommited  = offsetCommited;
            this.offsetFin       = offsetFin;
            this.lag             = lag;
        }

        public String getTopico()              { return topico; }
        public void setTopico(String v)        { this.topico = v; }

        public int getParticion()              { return particion; }
        public void setParticion(int v)        { this.particion = v; }

        public long getOffsetCommited()        { return offsetCommited; }
        public void setOffsetCommited(long v)  { this.offsetCommited = v; }

        public long getOffsetFin()             { return offsetFin; }
        public void setOffsetFin(long v)       { this.offsetFin = v; }

        public long getLag()                   { return lag; }
        public void setLag(long v)             { this.lag = v; }
    }
}
