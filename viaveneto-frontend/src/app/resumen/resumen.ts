import { Component, computed, inject, signal } from '@angular/core';
import { Api } from '../comun/api';
import { Avisos } from '../comun/avisos';
import { Ayuda } from '../comun/ayuda';
import { PlataPipe } from '../comun/formato';
import { nombreMedio } from '../comun/medios';
import { Resumen, TipoPedido } from '../comun/modelos';

type Periodo = 'hoy' | 'semana' | 'mes' | 'mesPasado' | 'otro';

const NOMBRE_TIPO: Record<TipoPedido, string> = { MESA: 'Mesas', PARA_LLEVAR: 'Para llevar', DELIVERY: 'Rappi' };

/** La fecha de hoy en la PC/tablet, como "2026-12-04". */
const iso = (fecha: Date) =>
  `${fecha.getFullYear()}-${String(fecha.getMonth() + 1).padStart(2, '0')}-${String(fecha.getDate()).padStart(2, '0')}`;

/** Cómo le fue al negocio: ventas por día, medios de pago, cada moza y los platos que más y menos salen. */
@Component({
  selector: 'app-resumen',
  imports: [PlataPipe, Ayuda],
  styleUrl: './resumen.css',
  templateUrl: './resumen.html',
})
export class ResumenPagina {
  private readonly api = inject(Api);
  private readonly avisos = inject(Avisos);

  protected readonly NOMBRE_TIPO = NOMBRE_TIPO;
  protected readonly nombreMedio = nombreMedio;
  protected readonly periodo = signal<Periodo>('mes');
  protected readonly desde = signal('');
  protected readonly hasta = signal('');
  protected readonly resumen = signal<Resumen | null>(null);
  protected readonly cargando = signal(false);

  /** El día que más vendió, para dibujar las barras proporcionales. */
  private readonly maximoDia = computed(() => Math.max(1, ...(this.resumen()?.porDia.map((d) => d.ventas) ?? [])));
  /** Los días se muestran del más nuevo al más viejo, que es lo que más se mira. */
  protected readonly dias = computed(() => [...(this.resumen()?.porDia ?? [])].reverse());

  constructor() {
    this.elegir('mes');
  }

  protected elegir(periodo: Periodo) {
    this.periodo.set(periodo);
    const hoy = new Date();
    const y = hoy.getFullYear();
    const m = hoy.getMonth();
    switch (periodo) {
      case 'hoy':
        this.cargar(iso(hoy), iso(hoy));
        break;
      case 'semana':
        this.cargar(iso(new Date(y, m, hoy.getDate() - 6)), iso(hoy));
        break;
      case 'mes':
        this.cargar(iso(new Date(y, m, 1)), iso(hoy));
        break;
      case 'mesPasado':
        this.cargar(iso(new Date(y, m - 1, 1)), iso(new Date(y, m, 0)));
        break;
      case 'otro':
        // Deja las fechas que estaban para que elijan otras
        break;
    }
  }

  protected verOtroPeriodo() {
    if (this.desde() && this.hasta()) this.cargar(this.desde(), this.hasta());
  }

  protected anchoBarra(ventas: number) {
    return `${Math.round((ventas / this.maximoDia()) * 100)}%`;
  }

  protected nombreDia(fecha: string) {
    const [y, m, d] = fecha.split('-').map(Number);
    return new Date(y, m - 1, d).toLocaleDateString('es-AR', { weekday: 'short', day: '2-digit', month: '2-digit' });
  }

  private async cargar(desde: string, hasta: string) {
    this.desde.set(desde);
    this.hasta.set(hasta);
    this.cargando.set(true);
    try {
      this.resumen.set(await this.api.resumen(desde, hasta));
    } catch (error) {
      this.avisos.error((error as Error).message);
    } finally {
      this.cargando.set(false);
    }
  }
}
