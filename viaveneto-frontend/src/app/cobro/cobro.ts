import { Component, OnInit, computed, inject, input, numberAttribute, signal } from '@angular/core';
import { Ayuda } from '../comun/ayuda';
import { RouterLink } from '@angular/router';
import { Api } from '../comun/api';
import { Avisos } from '../comun/avisos';
import { PlataPipe } from '../comun/formato';
import { DESCUENTO_EFECTIVO, MEDIOS, MEDIOS_LOCAL, nombreMedio } from '../comun/medios';
import { CobroPoint, ItemPedido, MedioPago, PedidoDetalle } from '../comun/modelos';
import { abrirTicket } from '../ticket/abrir-ticket';
import { EsperandoPoint } from './esperando-point';

/** Cómo se arma el monto de este pago: todo lo que falta, en partes iguales o eligiendo los platos de cada uno. */
type Forma = 'todo' | 'partes' | 'platos';

/** POINT: se cobra con el Point de Mercado Pago y el medio (débito, crédito o QR) lo dice el Point. */
type MedioElegido = MedioPago | 'POINT';

const MAXIMO_PARTES = 20;

@Component({
  selector: 'app-cobro',
  imports: [PlataPipe, RouterLink, EsperandoPoint, Ayuda],
  styleUrl: './cobro.css',
  templateUrl: './cobro.html',
})
export class Cobro implements OnInit {
  readonly id = input.required({ transform: numberAttribute });

  private readonly api = inject(Api);
  private readonly avisos = inject(Avisos);

  protected readonly DESCUENTO_EFECTIVO = DESCUENTO_EFECTIVO;
  protected readonly nombreMedio = nombreMedio;

  protected readonly pedido = signal<PedidoDetalle | null>(null);
  protected readonly forma = signal<Forma>('todo');
  protected readonly partes = signal(2);
  /** Cuántas unidades de cada línea paga esta persona (forma "platos"). */
  protected readonly elegidos = signal<Record<number, number>>({});
  protected readonly monto = signal<number | null>(null);
  protected readonly medio = signal<MedioElegido | null>(null);
  /** Si el Point está conectado y elegido en Carta y mesas → Point. */
  protected readonly hayPoint = signal(false);
  /** El cobro que está esperando en el Point (mientras tanto no se puede cobrar otra cosa). */
  protected readonly cobroPoint = signal<CobroPoint | null>(null);
  protected readonly recibido = signal<number | null>(null);
  protected readonly propina = signal<number | null>(null);
  protected readonly trabajando = signal(false);

  protected readonly titulo = computed(() => this.pedido()?.titulo ?? 'Pedido');
  /** Los de Rappi se cobran con Rappi; en el local, con los medios de siempre. */
  protected readonly medios = computed(() =>
    this.pedido()?.tipo === 'DELIVERY' ? MEDIOS.filter((m) => m.medio === 'RAPPI') : MEDIOS_LOCAL,
  );
  protected readonly saldo = computed(() => this.pedido()?.saldo ?? 0);
  protected readonly cobrada = computed(() => this.pedido()?.estado === 'CERRADO');
  /** El porcentaje que se está escribiendo en "Otro %" (por ejemplo, 15 para un cliente de siempre). */
  protected readonly otroDescuento = signal<number | null>(null);
  /** "Se lo dejo en $45.000": el total que se le quiere cobrar a la mesa. */
  protected readonly otroTotal = signal<number | null>(null);

  protected readonly aPagar = computed(() => (this.monto() ?? 0) + (this.propina() ?? 0));
  protected readonly vuelto = computed(() => {
    const recibido = this.recibido();
    return recibido === null ? null : recibido - this.aPagar();
  });
  /** Billetes con los que probablemente pague, para no tener que escribir. */
  protected readonly billetes = computed(() => {
    const total = this.aPagar();
    if (!total) return [];
    const redondeos = [1000, 10000, 20000].map((b) => Math.ceil(total / b) * b);
    return [...new Set([total, ...redondeos])].sort((a, b) => a - b);
  });
  protected readonly puedeCobrar = computed(() => {
    const monto = this.monto() ?? 0;
    const vuelto = this.vuelto();
    return !this.trabajando() && !!this.medio() && monto > 0 && monto <= this.saldo() && (vuelto === null || vuelto >= 0);
  });

  async ngOnInit() {
    try {
      this.actualizar(await this.api.pedido(this.id()));
      this.elegirForma('todo');
      if (this.pedido()?.tipo === 'DELIVERY') this.medio.set('RAPPI');
      await this.prepararPoint();
    } catch (error) {
      this.avisos.error((error as Error).message);
    }
  }

  // ---------- Cuánto paga ----------

  protected elegirForma(forma: Forma) {
    this.forma.set(forma);
    this.elegidos.set({});
    this.recalcularMonto();
  }

  protected cambiarPartes(diferencia: number) {
    this.partes.update((n) => Math.min(MAXIMO_PARTES, Math.max(1, n + diferencia)));
    this.recalcularMonto();
  }

  protected elegidosDe(item: ItemPedido) {
    return this.elegidos()[item.id] ?? 0;
  }

  protected cambiarElegido(item: ItemPedido, diferencia: number) {
    const cantidad = Math.min(item.cantidad, Math.max(0, this.elegidosDe(item) + diferencia));
    this.elegidos.update((actual) => ({ ...actual, [item.id]: cantidad }));
    this.recalcularMonto();
  }

  protected escribirMonto(valor: string) {
    this.monto.set(valor === '' ? null : Number(valor));
  }

  // ---------- Con qué paga ----------

  /** "con débito", "con efectivo", pero "con Rappi" (es un nombre propio). */
  protected medioEnTexto(medio: MedioElegido) {
    if (medio === 'POINT') return 'el Point';
    return medio === 'RAPPI' ? 'Rappi' : nombreMedio(medio).toLowerCase();
  }

  protected elegirMedio(medio: MedioElegido) {
    this.medio.set(medio);
    if (medio !== 'EFECTIVO') this.recibido.set(null);
  }

  protected escribirRecibido(valor: string) {
    this.recibido.set(valor === '' ? null : Number(valor));
  }

  protected escribirPropina(valor: string) {
    this.propina.set(valor === '' ? null : Number(valor));
  }

  protected propinaDiezPorCiento() {
    this.propina.set(Math.round((this.monto() ?? 0) * 0.1));
  }

  protected escribirOtroDescuento(valor: string) {
    this.otroDescuento.set(valor === '' ? null : Number(valor));
  }

  protected async cobrarOtroTotal() {
    const total = this.otroTotal();
    if (total === null) return;
    if (!Number.isFinite(total) || total < 0) {
      this.avisos.error('Poné cuánto le querés cobrar.');
      return;
    }
    await this.trabajar(async () => {
      this.actualizar(await this.api.acordarTotal(this.id(), total));
      this.otroTotal.set(null);
      this.recalcularMonto();
      this.avisos.ok(`Total a cobrar: $ ${total.toLocaleString('es-AR')}`);
    });
  }

  /** 0 lo saca. Cualquier porcentaje entero entre 1 y 100 se aplica a toda la mesa. */
  protected async ponerDescuento(porcentaje: number | null) {
    if (porcentaje === null) return;
    if (!Number.isInteger(porcentaje) || porcentaje < 0 || porcentaje > 100) {
      this.avisos.error('Poné un porcentaje entero entre 1 y 100.');
      return;
    }
    await this.trabajar(async () => {
      this.actualizar(await this.api.aplicarDescuento(this.id(), porcentaje));
      this.otroDescuento.set(null);
      this.recalcularMonto();
      this.avisos.ok(porcentaje ? `Descuento del ${porcentaje}% aplicado` : 'Descuento sacado');
    });
  }

  // ---------- Cobrar ----------

  protected async cobrar() {
    const medio = this.medio();
    const monto = this.monto();
    if (!medio || !monto) return;
    if (medio === 'POINT') {
      await this.trabajar(async () =>
        this.cobroPoint.set(await this.api.cobrarConPoint(this.id(), monto, this.propina() ?? 0)),
      );
      return;
    }
    await this.trabajar(async () => {
      const actualizado = await this.api.cobrar(this.id(), {
        medio,
        monto,
        propina: this.propina() ?? 0,
        recibido: medio === 'EFECTIVO' ? this.recibido() : null,
      });
      this.actualizar(actualizado);
      const vuelto = this.vuelto();
      this.avisos.ok(
        vuelto ? `Cobrado. Vuelto: $ ${vuelto.toLocaleString('es-AR')}` : `Cobrado con ${this.medioEnTexto(medio)}`,
      );
      this.prepararSiguientePago();
    });
  }

  /** El Point terminó: si se aprobó ya quedó anotado; si no, se avisa por qué. */
  protected async terminoPoint(cobro: CobroPoint) {
    this.cobroPoint.set(null);
    if (cobro.estado === 'APROBADO') {
      this.actualizar(await this.api.pedido(this.id()));
      this.avisos.ok(`Cobrado con el Point (${cobro.medio ? nombreMedio(cobro.medio) : 'tarjeta'})`);
      this.prepararSiguientePago();
    } else if (cobro.estado === 'REVISAR') {
      this.actualizar(await this.api.pedido(this.id()));
      this.recalcularMonto();
    } else {
      this.avisos.error(cobro.detalle ?? 'No se cobró.');
    }
  }

  protected async borrarPago(pagoId: number) {
    if (!confirm('¿Borrar este pago? Usalo solo si se cargó mal.')) return;
    await this.trabajar(async () => {
      this.actualizar(await this.api.anularPago(this.id(), pagoId));
      this.recalcularMonto();
    });
  }

  protected async marcarFacturado(facturado: boolean) {
    await this.trabajar(async () => this.actualizar(await this.api.marcarFacturado(this.id(), facturado)));
  }

  protected imprimirTicket() {
    abrirTicket(this.id());
  }

  private prepararSiguientePago() {
    this.medio.set(this.pedido()?.tipo === 'DELIVERY' ? 'RAPPI' : null);
    this.recibido.set(null);
    this.propina.set(null);
    if (this.forma() === 'partes') {
      // Una parte menos por pagar: la última se lleva lo que quede por redondeo.
      this.partes.update((n) => Math.max(1, n - 1));
    }
    this.elegidos.set({});
    this.recalcularMonto();
  }

  private recalcularMonto() {
    const saldo = this.saldo();
    const pedido = this.pedido();
    if (!pedido || saldo <= 0) {
      this.monto.set(null);
      return;
    }
    switch (this.forma()) {
      case 'todo':
        this.monto.set(saldo);
        break;
      case 'partes':
        this.monto.set(this.partes() <= 1 ? saldo : Math.round(saldo / this.partes()));
        break;
      case 'platos': {
        const bruto = pedido.items.reduce((suma, i) => suma + this.elegidosDe(i) * i.precioUnitario, 0);
        const conDescuento = Math.round(bruto * (1 - pedido.descuentoPorcentaje / 100));
        this.monto.set(conDescuento ? Math.min(conDescuento, saldo) : null);
        break;
      }
    }
  }

  /** Si el Point está listo se ofrece; y si quedó un cobro esperando (se recargó la pantalla), se retoma. */
  private async prepararPoint() {
    if (this.pedido()?.tipo === 'DELIVERY') return;
    try {
      const estado = await this.api.estadoPoint();
      this.hayPoint.set(estado.conectado && !!estado.terminalId);
      if (this.hayPoint()) this.cobroPoint.set(await this.api.cobroPointEnCurso(this.id()));
    } catch {
      this.hayPoint.set(false); // sin Point se cobra como siempre
    }
  }

  private actualizar(pedido: PedidoDetalle) {
    this.pedido.set(pedido);
  }

  private async trabajar(accion: () => Promise<void>) {
    this.trabajando.set(true);
    try {
      await accion();
    } catch (error) {
      this.avisos.error((error as Error).message);
    } finally {
      this.trabajando.set(false);
    }
  }
}
