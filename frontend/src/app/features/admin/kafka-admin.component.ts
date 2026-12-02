import { CommonModule } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ToastService } from '../../core/toast/toast.service';
import {
  ClusterInfo,
  ConsumerGroupInfo,
  ConsumerGroupOffsets,
  KafkaAdminService,
  TopicInfo,
  TopicRequest,
} from './kafka-admin.service';

@Component({
  selector: 'app-kafka-admin',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="toolbar">
      <h2 class="page-title">Panel Kafka Admin</h2>
      <button class="btn btn-ghost btn-sm" (click)="cargar()" [disabled]="cargando">
        {{ cargando ? 'Cargando...' : 'Actualizar' }}
      </button>
    </div>

    <!-- Sin conexión -->
    <div class="rabbit-offline" *ngIf="!cargando && sinConexion">
      <div class="rabbit-offline-icon">🔌</div>
      <p>No se pudo conectar con ms-kafka-admin</p>
      <span class="rabbit-offline-hint">¿Está corriendo en :8084?</span>
      <button class="btn btn-ghost btn-sm" (click)="cargar()">Reintentar</button>
    </div>

    <div *ngIf="!cargando && !sinConexion">

      <!-- Info Clúster -->
      <div *ngIf="cluster" style="margin-bottom:24px;display:flex;gap:12px;flex-wrap:wrap">
        <div class="rabbit-card" style="flex:1;min-width:160px">
          <div class="queue-stat">Cluster ID <span style="font-size:11px">{{ cluster.clusterId }}</span></div>
          <div class="queue-stat">Brokers <span>{{ cluster.brokers }}</span></div>
          <div class="queue-stat">Controller <span>broker-{{ cluster.controllerBrokerId }}</span></div>
        </div>
      </div>

      <!-- ── Tópicos ── -->
      <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:16px">
        <h3 class="rabbit-section-title" style="margin:0">Tópicos ({{ topicos.length }})</h3>
        <button class="btn btn-primary btn-sm" (click)="toggleFormTopico()">
          {{ mostrarFormTopico ? 'Cancelar' : '+ Nuevo tópico' }}
        </button>
      </div>

      <!-- Formulario nuevo tópico -->
      <div *ngIf="mostrarFormTopico" class="rabbit-card" style="margin-bottom:20px;display:flex;flex-direction:column;gap:10px">
        <strong>Crear tópico</strong>
        <input class="input-field" placeholder="Nombre del tópico" [(ngModel)]="nuevoTopico.nombre" />
        <div style="display:flex;gap:10px">
          <input class="input-field" type="number" placeholder="Particiones (default 3)"
                 [(ngModel)]="nuevoTopico.particiones" style="flex:1" />
          <input class="input-field" type="number" placeholder="Réplicas (default 3)"
                 [(ngModel)]="nuevoTopico.factorReplicacion" style="flex:1" />
        </div>
        <input class="input-field" placeholder="retention.ms (ej: 604800000)"
               [(ngModel)]="retentionMs" />
        <button class="btn btn-primary btn-sm" (click)="crearTopico()" [disabled]="creandoTopico">
          {{ creandoTopico ? 'Creando...' : 'Crear tópico' }}
        </button>
      </div>

      <!-- Lista de tópicos -->
      <div class="rabbit-grid">
        <div class="rabbit-card" *ngFor="let t of topicos">
          <div class="queue-name">{{ t.nombre }}</div>
          <div class="queue-stat">Particiones   <span>{{ t.particiones }}</span></div>
          <div class="queue-stat">Réplicas      <span>{{ t.factorReplicacion }}</span></div>
          <div class="queue-stat">Interno
            <span [style.color]="t.interno ? 'var(--text-dim)' : 'var(--green)'">
              {{ t.interno ? 'Sí' : 'No' }}
            </span>
          </div>
          <!-- Configuraciones no-default -->
          <div *ngFor="let cfg of configEntries(t.configuraciones)" class="queue-stat" style="font-size:11px">
            {{ cfg[0] }} <span>{{ cfg[1] }}</span>
          </div>
          <button
            class="btn btn-danger btn-sm"
            style="margin-top:10px;width:100%"
            (click)="eliminarTopico(t.nombre)"
            [disabled]="t.interno || eliminandoTopico === t.nombre"
          >
            {{ t.interno ? 'Interno' : eliminandoTopico === t.nombre ? 'Eliminando...' : 'Eliminar' }}
          </button>
        </div>
      </div>

      <!-- ── Consumer Groups ── -->
      <h3 class="rabbit-section-title" style="margin-top:28px">Consumer Groups ({{ groups.length }})</h3>
      <div class="rabbit-grid">
        <div class="rabbit-card" *ngFor="let g of groups">
          <div class="queue-name" style="font-size:13px">{{ g.groupId }}</div>
          <div class="queue-stat">Estado
            <span [style.color]="g.estado === 'Stable' ? 'var(--green)' : 'var(--yellow)'">
              {{ g.estado }}
            </span>
          </div>
          <div class="queue-stat">Miembros      <span>{{ g.miembros }}</span></div>
          <div class="queue-stat">Asignador     <span style="font-size:11px">{{ g.particionAsignador || '-' }}</span></div>
          <button
            class="btn btn-ghost btn-sm"
            style="margin-top:8px;width:100%"
            (click)="verOffsets(g.groupId)"
            [disabled]="cargandoOffsets === g.groupId"
          >
            {{ cargandoOffsets === g.groupId ? 'Cargando...' : 'Ver offsets / lag' }}
          </button>
        </div>
      </div>

      <!-- Panel de offsets -->
      <div *ngIf="offsetsActivos" class="rabbit-card" style="margin-top:20px">
        <strong>Offsets — {{ offsetsActivos.groupId }}</strong>
        <div class="queue-stat" style="margin:8px 0">
          Lag total <span [style.color]="offsetsActivos.lagTotal > 0 ? 'var(--yellow)' : 'var(--green)'">
            {{ offsetsActivos.lagTotal }}
          </span>
        </div>
        <table style="width:100%;border-collapse:collapse;font-size:12px;margin-top:8px">
          <thead>
            <tr style="color:var(--text-dim);border-bottom:1px solid var(--border)">
              <th style="text-align:left;padding:4px 8px">Tópico</th>
              <th style="padding:4px 8px">Part.</th>
              <th style="padding:4px 8px">Committed</th>
              <th style="padding:4px 8px">Fin</th>
              <th style="padding:4px 8px">Lag</th>
            </tr>
          </thead>
          <tbody>
            <tr *ngFor="let p of offsetsActivos.particiones"
                style="border-bottom:1px solid var(--border)">
              <td style="padding:4px 8px">{{ p.topico }}</td>
              <td style="text-align:center;padding:4px 8px">{{ p.particion }}</td>
              <td style="text-align:right;padding:4px 8px">{{ p.offsetCommited }}</td>
              <td style="text-align:right;padding:4px 8px">{{ p.offsetFin }}</td>
              <td style="text-align:right;padding:4px 8px"
                  [style.color]="p.lag > 0 ? 'var(--yellow)' : 'var(--green)'">
                {{ p.lag }}
              </td>
            </tr>
          </tbody>
        </table>
        <button class="btn btn-ghost btn-sm" style="margin-top:12px" (click)="offsetsActivos = null">
          Cerrar
        </button>
      </div>

    </div>
  `,
})
export class KafkaAdminComponent implements OnInit {
  topicos: TopicInfo[] = [];
  groups: ConsumerGroupInfo[] = [];
  cluster: ClusterInfo | null = null;
  offsetsActivos: ConsumerGroupOffsets | null = null;

  cargando = true;
  sinConexion = false;
  mostrarFormTopico = false;
  creandoTopico = false;
  eliminandoTopico: string | null = null;
  cargandoOffsets: string | null = null;

  nuevoTopico: TopicRequest = { nombre: '', particiones: 3, factorReplicacion: 3 };
  retentionMs = '';

  constructor(
    private kafkaAdminSvc: KafkaAdminService,
    private toastSvc: ToastService,
  ) {}

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.sinConexion = false;

    this.kafkaAdminSvc.infoCluster().subscribe({
      next: info => {
        this.cluster = info;
        this.cargarTopicos();
      },
      error: err => {
        this.sinConexion = true;
        this.cargando = false;
        this.toastSvc.error(`No se pudo conectar con ms-kafka-admin (HTTP ${err?.status ?? '?'}).`);
      },
    });
  }

  private cargarTopicos(): void {
    this.kafkaAdminSvc.listarTopicos().subscribe({
      next: data => {
        this.topicos = data.sort((a, b) => a.nombre.localeCompare(b.nombre));
        this.cargarGroups();
      },
      error: () => {
        this.cargando = false;
        this.toastSvc.aviso('No se pudieron cargar los tópicos.');
      },
    });
  }

  private cargarGroups(): void {
    this.kafkaAdminSvc.listarConsumerGroups().subscribe({
      next: data => {
        this.groups = data.sort((a, b) => a.groupId.localeCompare(b.groupId));
        this.cargando = false;
      },
      error: () => {
        this.cargando = false;
        this.toastSvc.aviso('No se pudieron cargar los consumer groups.');
      },
    });
  }

  toggleFormTopico(): void {
    this.mostrarFormTopico = !this.mostrarFormTopico;
    this.nuevoTopico = { nombre: '', particiones: 3, factorReplicacion: 3 };
    this.retentionMs = '';
  }

  crearTopico(): void {
    if (!this.nuevoTopico.nombre?.trim()) {
      this.toastSvc.aviso('Debes ingresar un nombre para el tópico.');
      return;
    }
    this.creandoTopico = true;

    const request: TopicRequest = { ...this.nuevoTopico };
    if (this.retentionMs.trim()) {
      request.configuraciones = { 'retention.ms': this.retentionMs.trim() };
    }

    this.kafkaAdminSvc.crearTopico(request).subscribe({
      next: res => {
        this.toastSvc.exito(res.mensaje);
        this.creandoTopico = false;
        this.mostrarFormTopico = false;
        this.cargarTopicos();
      },
      error: err => {
        this.creandoTopico = false;
        this.toastSvc.error(`Error al crear tópico (HTTP ${err?.status ?? '?'}).`);
      },
    });
  }

  eliminarTopico(nombre: string): void {
    if (!confirm(`¿Eliminar el tópico "${nombre}"? Esta acción es irreversible.`)) return;
    this.eliminandoTopico = nombre;

    this.kafkaAdminSvc.eliminarTopico(nombre).subscribe({
      next: res => {
        this.topicos = this.topicos.filter(t => t.nombre !== nombre);
        this.eliminandoTopico = null;
        this.toastSvc.exito(res.mensaje);
      },
      error: err => {
        this.eliminandoTopico = null;
        this.toastSvc.error(`Error al eliminar tópico (HTTP ${err?.status ?? '?'}).`);
      },
    });
  }

  verOffsets(groupId: string): void {
    this.cargandoOffsets = groupId;
    this.offsetsActivos = null;

    this.kafkaAdminSvc.obtenerOffsets(groupId).subscribe({
      next: data => {
        this.offsetsActivos = data;
        this.cargandoOffsets = null;
      },
      error: err => {
        this.cargandoOffsets = null;
        this.toastSvc.aviso(`No se pudieron obtener offsets para "${groupId}" (HTTP ${err?.status ?? '?'}).`);
      },
    });
  }

  configEntries(cfg: Record<string, string>): [string, string][] {
    if (!cfg) return [];
    return Object.entries(cfg);
  }
}
