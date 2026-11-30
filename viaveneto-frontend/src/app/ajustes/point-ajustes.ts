import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api } from '../comun/api';
import { Avisos } from '../comun/avisos';
import { EstadoPoint, TerminalPoint } from '../comun/modelos';

/** El Point de prueba que da Mercado Pago cuando no hay un Point físico (solo con credenciales de prueba). */
const POINT_DE_PRUEBA = 'NEWLAND_N950__SBX0000001';

/** Conectar el Point de Mercado Pago: pegar la clave (Access Token) y elegir cuál Point usar. */
@Component({
  selector: 'app-point-ajustes',
  imports: [FormsModule],
  template: `
    <h2>Point de Mercado Pago</h2>
    <section class="tarjeta">
      @if (estado(); as e) {
        @if (e.conectado && e.terminalId && !cambiando()) {
          <p class="ok">✅ Conectado al Point <strong>…{{ final(e.terminalId) }}</strong></p>
          <p class="ayuda">En "Cobrar" aparece el botón 📲 Point: el monto va solo al Point y el pago se anota solo.</p>
          <div class="botones">
            <button [disabled]="trabajando()" (click)="cambiarPoint()">Cambiar de Point</button>
            <button [disabled]="trabajando()" (click)="cambiarClave()">Cambiar la clave</button>
            <button [disabled]="trabajando()" (click)="desconectar()">Desconectar</button>
          </div>
        } @else if (e.conectado && !pidiendoClave()) {
          <p><strong>¿Cuál Point usan para cobrar?</strong> El número es el que está atrás del Point.</p>
          @for (t of terminales(); track t.id) {
            <div class="terminal">
              <span>Point …<strong>{{ final(t.id) }}</strong> <small>{{ t.modo === 'PDV' ? '(ya integrado)' : '' }}</small></span>
              <button class="primario" [disabled]="trabajando()" (click)="elegir(t.id)">Usar este</button>
            </div>
          } @empty {
            <p class="ayuda">Mercado Pago no muestra ningún Point en esta cuenta. Fijate que el Point esté vinculado a la
              misma cuenta. Para probar con credenciales de prueba podés usar el Point virtual:</p>
            <div class="fila-form">
              <label>Point<input [(ngModel)]="manual" [placeholder]="POINT_DE_PRUEBA" /></label>
              <button class="primario" [disabled]="trabajando() || !manual.trim()" (click)="elegir(manual)">Usar este</button>
            </div>
          }
          <p class="ayuda">Al elegirlo se pasa a "modo integrado": recibe los cobros desde el sistema.</p>
          @if (e.terminalId) { <button [disabled]="trabajando()" (click)="cambiando.set(false)">Volver</button> }
        } @else {
          <p>Para cobrar con el Point desde el sistema, pegá el <strong>Access Token de producción</strong> de la aplicación
            que creaste en Mercado Pago Developers (los pasos están en la guía de instalación).</p>
          <div class="fila-form">
            <label>Access Token
              <input type="password" autocomplete="off" [(ngModel)]="clave" placeholder="APP_USR-..." />
            </label>
            <button class="primario" [disabled]="trabajando() || !clave.trim()" (click)="conectar()">Conectar</button>
          </div>
          <p class="ayuda">La clave queda guardada solo en esta PC y no se vuelve a mostrar.</p>
          @if (e.conectado) { <button [disabled]="trabajando()" (click)="pidiendoClave.set(false); cambiando.set(false)">Volver</button> }
        }
      } @else {
        <p class="ayuda">Cargando…</p>
      }
    </section>
  `,
  styles: `
    .fila-form { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 12px; margin-bottom: 12px; }
    label { display: flex; flex-direction: column; gap: 4px; font-weight: 600; font-size: 0.95rem; flex: 1 1 260px; }
    .ayuda { color: var(--suave); font-size: 0.95rem; }
    .ok { font-size: 1.15rem; margin: 0 0 8px; }
    .botones { display: flex; flex-wrap: wrap; gap: 8px; }
    .terminal { display: flex; justify-content: space-between; align-items: center; gap: 8px; padding: 8px 0; border-bottom: 1px solid var(--borde); }
    .terminal small { color: var(--suave); }
  `,
})
export class PointAjustes {
  private readonly api = inject(Api);
  private readonly avisos = inject(Avisos);

  protected readonly POINT_DE_PRUEBA = POINT_DE_PRUEBA;
  protected readonly estado = signal<EstadoPoint | null>(null);
  protected readonly terminales = signal<TerminalPoint[]>([]);
  protected readonly trabajando = signal(false);
  /** Eligiendo otro Point aunque ya haya uno. */
  protected readonly cambiando = signal(false);
  /** Pegando una clave nueva aunque ya haya una. */
  protected readonly pidiendoClave = signal(false);
  protected clave = '';
  protected manual = '';

  constructor() {
    this.cargar();
  }

  /** Los últimos números del Point, que son los que figuran atrás del aparato. */
  protected final(terminalId: string) {
    return terminalId.slice(-6);
  }

  protected async conectar() {
    await this.hacer(async () => {
      this.terminales.set(await this.api.conectarPoint(this.clave));
      this.clave = '';
      this.pidiendoClave.set(false);
      this.cambiando.set(true);
      this.estado.set(await this.api.estadoPoint());
      this.avisos.ok('Mercado Pago aceptó la clave. Ahora elegí el Point.');
    });
  }

  protected async elegir(terminalId: string) {
    await this.hacer(async () => {
      this.estado.set(await this.api.elegirPoint(terminalId));
      this.cambiando.set(false);
      this.avisos.ok('Point conectado. Si el Point lo pide, reinicialo.');
    });
  }

  protected async cambiarPoint() {
    await this.hacer(async () => {
      this.terminales.set(await this.api.terminalesPoint());
      this.cambiando.set(true);
    });
  }

  protected cambiarClave() {
    this.cambiando.set(true);
    this.pidiendoClave.set(true);
  }

  protected async desconectar() {
    if (!confirm('¿Desconectar el Point? Se va a poder cobrar con tarjeta igual, cargándolo a mano.')) return;
    await this.hacer(async () => {
      await this.api.desconectarPoint();
      this.estado.set(await this.api.estadoPoint());
      this.cambiando.set(false);
    });
  }

  private async cargar() {
    try {
      const estado = await this.api.estadoPoint();
      this.estado.set(estado);
      if (estado.conectado && !estado.terminalId) this.terminales.set(await this.api.terminalesPoint());
    } catch (error) {
      this.estado.set({ conectado: false, terminalId: null });
      this.avisos.error((error as Error).message);
    }
  }

  private async hacer(accion: () => Promise<void>) {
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
