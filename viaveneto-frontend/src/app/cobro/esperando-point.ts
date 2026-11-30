import { Component, OnDestroy, OnInit, inject, input, output, signal } from '@angular/core';
import { Api } from '../comun/api';
import { PlataPipe } from '../comun/formato';
import { CobroPoint } from '../comun/modelos';

const CADA_MS = 3000;

/**
 * Mientras el cliente paga en el Point: le pregunta al sistema cada 3 segundos cómo va.
 * Avisa con `terminado` cuando se aprobó, se rechazó, se canceló o venció.
 */
@Component({
  selector: 'app-esperando-point',
  imports: [PlataPipe],
  template: `
    @if (cobro(); as c) {
      @if (c.estado === 'REVISAR') {
        <div class="point revisar">
          <p class="titulo">⚠️ Revisá el cobro del Point</p>
          <p>{{ c.detalle }}</p>
          <button class="primario" (click)="terminado.emit(c)">Entendido</button>
        </div>
      } @else {
        <div class="point">
          <p class="titulo">📲 Pasá la tarjeta en el Point</p>
          <p class="monto">{{ c.monto + c.propina | plata }}</p>
          @if (c.propina) { <p class="chico">({{ c.monto | plata }} + {{ c.propina | plata }} de propina)</p> }
          <p class="esperando"><span class="punto"></span>Esperando el pago…</p>
          @if (c.detalle) { <p class="chico">{{ c.detalle }}</p> }
          @if (sinRespuesta()) { <p class="chico">Mercado Pago no responde, sigo intentando…</p> }
          <button (click)="cancelar()" [disabled]="cancelando()">{{ cancelando() ? 'Cancelando…' : 'Cancelar cobro' }}</button>
        </div>
      }
    }
  `,
  styles: `
    .point { text-align: center; padding: 20px 16px; border-radius: var(--radio); border: 3px solid #009ee3; background: #e8f6fd; }
    .point.revisar { border-color: #e0b100; background: #fff6d6; text-align: left; }
    .titulo { font-size: 1.4rem; font-weight: 800; margin: 0 0 8px; }
    .monto { font-size: 2.4rem; font-weight: 800; margin: 4px 0; font-variant-numeric: tabular-nums; }
    .chico { color: var(--suave); margin: 4px 0; }
    .esperando { display: flex; align-items: center; justify-content: center; gap: 10px; font-weight: 700; margin: 14px 0; }
    .punto { width: 14px; height: 14px; border-radius: 50%; background: #009ee3; animation: latido 1.2s ease-in-out infinite; }
    button { width: 100%; min-height: 60px; margin-top: 8px; }
    @keyframes latido { 50% { opacity: 0.25; transform: scale(0.7); } }
    @media (prefers-reduced-motion: reduce) { .punto { animation: none; } }
  `,
})
export class EsperandoPoint implements OnInit, OnDestroy {
  readonly inicial = input.required<CobroPoint>();
  readonly terminado = output<CobroPoint>();

  private readonly api = inject(Api);
  protected readonly cobro = signal<CobroPoint | null>(null);
  protected readonly cancelando = signal(false);
  protected readonly sinRespuesta = signal(false);
  private temporizador?: ReturnType<typeof setTimeout>;
  private activo = true;

  ngOnInit() {
    this.cobro.set(this.inicial());
    this.programar();
  }

  ngOnDestroy() {
    this.activo = false;
    clearTimeout(this.temporizador);
  }

  protected async cancelar() {
    const c = this.cobro();
    if (!c) return;
    this.cancelando.set(true);
    try {
      this.mostrar(await this.api.cancelarCobroPoint(c.id));
    } catch (error) {
      this.cobro.set({ ...c, detalle: (error as Error).message });
    } finally {
      this.cancelando.set(false);
    }
  }

  private programar() {
    clearTimeout(this.temporizador);
    if (!this.activo) return;
    this.temporizador = setTimeout(() => this.consultar(), CADA_MS);
  }

  private async consultar() {
    const c = this.cobro();
    if (!c || !this.activo) return;
    try {
      this.mostrar(await this.api.consultarCobroPoint(c.id));
      this.sinRespuesta.set(false);
    } catch {
      this.sinRespuesta.set(true);
      this.programar();
    }
  }

  private mostrar(cobro: CobroPoint) {
    this.cobro.set(cobro);
    if (cobro.estado === 'ESPERANDO') {
      this.programar();
    } else if (cobro.estado !== 'REVISAR') {
      this.activo = false;
      this.terminado.emit(cobro);
    } else {
      this.activo = false;
    }
  }
}
