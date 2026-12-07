import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api } from '../comun/api';
import { Avisos } from '../comun/avisos';
import { Ayuda } from '../comun/ayuda';
import { PlataPipe } from '../comun/formato';
import { nombreMedio } from '../comun/medios';
import { PedidoHistorial } from '../comun/modelos';

type Filtro = 'todas' | 'abiertas' | 'cobradas' | 'sinFacturar';

const iso = (fecha: Date) =>
  `${fecha.getFullYear()}-${String(fecha.getMonth() + 1).padStart(2, '0')}-${String(fecha.getDate()).padStart(2, '0')}`;

const hora = (fechaIso: string | null) => (fechaIso ? fechaIso.slice(11, 16) : '');

/**
 * Todas las mesas y pedidos de un día, en el orden en que se abrieron, para repasarlos contra el
 * cuaderno al cerrar la caja y encontrar el que no cierra.
 */
@Component({
  selector: 'app-historial',
  imports: [PlataPipe, RouterLink, Ayuda],
  styleUrl: './historial.css',
  templateUrl: './historial.html',
})
export class HistorialPagina {
  private readonly api = inject(Api);
  private readonly avisos = inject(Avisos);

  protected readonly hora = hora;
  protected readonly fecha = signal(iso(new Date()));
  protected readonly filtro = signal<Filtro>('todas');
  protected readonly pedidos = signal<PedidoHistorial[]>([]);
  protected readonly cargando = signal(false);
  protected readonly eliminando = signal<PedidoHistorial | null>(null);
  protected readonly motivo = signal('');

  protected readonly esHoy = computed(() => this.fecha() === iso(new Date()));
  protected readonly abiertas = computed(() => this.pedidos().filter((p) => p.estado === 'ABIERTO'));
  protected readonly cobradas = computed(() => this.pedidos().filter((p) => p.estado === 'CERRADO'));
  protected readonly sinFacturar = computed(() => this.cobradas().filter((p) => !p.facturado && p.tipo !== 'DELIVERY'));
  protected readonly totalCobrado = computed(() => this.cobradas().reduce((s, p) => s + p.total, 0));
  protected readonly visibles = computed(() => {
    switch (this.filtro()) {
      case 'abiertas':
        return this.abiertas();
      case 'cobradas':
        return this.cobradas();
      case 'sinFacturar':
        return this.sinFacturar();
      default:
        return this.pedidos();
    }
  });
  protected readonly nombreDelDia = computed(() => {
    const [y, m, d] = this.fecha().split('-').map(Number);
    return new Date(y, m - 1, d).toLocaleDateString('es-AR', { weekday: 'long', day: 'numeric', month: 'long' });
  });

  constructor() {
    this.cargar();
  }

  protected moverDia(dias: number) {
    const [y, m, d] = this.fecha().split('-').map(Number);
    this.elegirFecha(iso(new Date(y, m - 1, d + dias)));
  }

  protected elegirFecha(fecha: string) {
    if (!fecha) return;
    this.fecha.set(fecha);
    this.cargar();
  }

  protected medios(pedido: PedidoHistorial) {
    return pedido.medios.map(nombreMedio).join(' + ');
  }

  /** Abierto hace más de un día: seguro quedó colgado de otra jornada. */
  protected deOtroDia(pedido: PedidoHistorial) {
    return pedido.abiertoEn.slice(0, 10) !== this.fecha();
  }

  protected pedirEliminar(pedido: PedidoHistorial) {
    this.motivo.set('');
    this.eliminando.set(pedido);
  }

  protected async eliminar() {
    const pedido = this.eliminando();
    if (!pedido) return;
    this.cargando.set(true);
    try {
      await this.api.eliminarPedido(pedido.id, this.motivo());
      this.avisos.ok(`${pedido.titulo} eliminada`);
      this.eliminando.set(null);
      await this.cargar();
    } catch (error) {
      this.avisos.error((error as Error).message);
      this.cargando.set(false);
    }
  }

  private async cargar() {
    this.cargando.set(true);
    try {
      this.pedidos.set(await this.api.historial(this.fecha()));
    } catch (error) {
      this.avisos.error((error as Error).message);
    } finally {
      this.cargando.set(false);
    }
  }
}
