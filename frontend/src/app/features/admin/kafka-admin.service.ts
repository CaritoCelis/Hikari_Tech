import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

// ── DTOs que espeja la API de ms-kafka-admin ──────────────────────────────────

export interface TopicInfo {
  nombre: string;
  particiones: number;
  factorReplicacion: number;
  interno: boolean;
  configuraciones: Record<string, string>;
}

export interface ConsumerGroupInfo {
  groupId: string;
  estado: string;
  miembros: number;
  particionAsignador: string;
}

export interface ParticionOffset {
  topico: string;
  particion: number;
  offsetCommited: number;
  offsetFin: number;
  lag: number;
}

export interface ConsumerGroupOffsets {
  groupId: string;
  lagTotal: number;
  particiones: ParticionOffset[];
}

export interface ClusterInfo {
  clusterId: string;
  brokers: number;
  controllerBrokerId: number;
}

export interface TopicRequest {
  nombre: string;
  particiones?: number;
  factorReplicacion?: number;
  configuraciones?: Record<string, string>;
}

// ── Servicio ──────────────────────────────────────────────────────────────────

@Injectable({ providedIn: 'root' })
export class KafkaAdminService {
  private base = `${environment.kafkaAdminBaseUrl}/kafka-admin`;

  constructor(private http: HttpClient) {}

  // ── Cluster ──────────────────────────────────────────────────────────────

  infoCluster(): Observable<ClusterInfo> {
    return this.http.get<ClusterInfo>(`${this.base}/cluster`);
  }

  // ── Tópicos ───────────────────────────────────────────────────────────────

  listarTopicos(): Observable<TopicInfo[]> {
    return this.http.get<TopicInfo[]>(`${this.base}/topics`);
  }

  obtenerTopico(nombre: string): Observable<TopicInfo> {
    return this.http.get<TopicInfo>(`${this.base}/topics/${encodeURIComponent(nombre)}`);
  }

  crearTopico(request: TopicRequest): Observable<{ mensaje: string; topico: string }> {
    return this.http.post<{ mensaje: string; topico: string }>(`${this.base}/topics`, request);
  }

  eliminarTopico(nombre: string): Observable<{ mensaje: string; topico: string }> {
    return this.http.delete<{ mensaje: string; topico: string }>(
      `${this.base}/topics/${encodeURIComponent(nombre)}`
    );
  }

  actualizarConfigTopico(
    nombre: string,
    config: Record<string, string>
  ): Observable<{ mensaje: string; topico: string }> {
    return this.http.patch<{ mensaje: string; topico: string }>(
      `${this.base}/topics/${encodeURIComponent(nombre)}/config`,
      config
    );
  }

  // ── Consumer Groups ───────────────────────────────────────────────────────

  listarConsumerGroups(): Observable<ConsumerGroupInfo[]> {
    return this.http.get<ConsumerGroupInfo[]>(`${this.base}/consumer-groups`);
  }

  obtenerOffsets(groupId: string): Observable<ConsumerGroupOffsets> {
    return this.http.get<ConsumerGroupOffsets>(
      `${this.base}/consumer-groups/${encodeURIComponent(groupId)}/offsets`
    );
  }

  eliminarConsumerGroup(groupId: string): Observable<{ mensaje: string }> {
    return this.http.delete<{ mensaje: string }>(
      `${this.base}/consumer-groups/${encodeURIComponent(groupId)}`
    );
  }
}
