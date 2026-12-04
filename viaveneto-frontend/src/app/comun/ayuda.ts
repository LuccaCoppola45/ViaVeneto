import { Component, computed, input, signal } from '@angular/core';
import { AYUDA, PantallaConAyuda } from './textos-ayuda';

/** Botón "?" que explica en pocas líneas para qué sirve la pantalla y cómo se usa. */
@Component({
  selector: 'app-ayuda',
  template: `
    <button class="ayuda-boton" (click)="abierta.set(true)" [attr.aria-label]="'Ayuda: cómo se usa ' + texto().titulo">?</button>
    @if (abierta()) {
      <div class="fondo-modal" (click)="abierta.set(false)">
        <div class="modal ayuda-modal" role="dialog" aria-modal="true" [attr.aria-label]="texto().titulo" (click)="$event.stopPropagation()">
          <h2>{{ texto().titulo }}</h2>
          <ul>
            @for (linea of texto().lineas; track $index) {
              <li>{{ linea }}</li>
            }
          </ul>
          <button class="primario" (click)="abierta.set(false)">Entendido</button>
        </div>
      </div>
    }
  `,
})
export class Ayuda {
  readonly pantalla = input.required<PantallaConAyuda>();
  protected readonly texto = computed(() => AYUDA[this.pantalla()]);
  protected readonly abierta = signal(false);
}
