import { Component, OnDestroy, OnInit, computed, inject, input, numberAttribute, signal } from '@angular/core';
import { Ayuda } from '../comun/ayuda';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../comun/api';
import { Avisos } from '../comun/avisos';
import { PlataPipe } from '../comun/formato';
import { Categoria, EstadoEntrega, ItemPedido, PedidoDetalle, Persona, Producto } from '../comun/modelos';
import { NOMBRE_ENTREGA } from '../comun/medios';
import { refrescarCadaRato } from '../comun/refresco';
import { abrirTicket } from '../ticket/abrir-ticket';

type Vista = 'carta' | 'cuenta';

/** Lo último que se agregó, para ofrecer ponerle una nota sin ir a "Pedido". */
type Agregado = { productoId: number; media: boolean; salsaId: number | null; nombre: string };

const SEGUNDOS_PARA_NOTA = 6;

/** Sin tildes ni mayúsculas: "ñoquis" encuentra "Ñoquis" y "milanesa" encuentra "MILANESA". */
const normalizar = (texto: string) =>
  texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();

const NOTAS_RAPIDAS = ['Sin sal', 'Sin cebolla', 'Sin TACC', 'Jugosa', 'A punto', 'Bien cocida', 'Para compartir', 'Aparte'];

@Component({
  selector: 'app-pedido',
  imports: [PlataPipe, RouterLink, Ayuda],
  styleUrl: './pedido.css',
  templateUrl: './pedido.html',
})
export class PedidoPagina implements OnInit, OnDestroy {
  readonly id = input.required({ transform: numberAttribute });

  private readonly api = inject(Api);
  private readonly avisos = inject(Avisos);
  private readonly router = inject(Router);

  protected readonly pedido = signal<PedidoDetalle | null>(null);
  protected readonly carta = signal<Categoria[]>([]);
  protected readonly categoriaElegidaId = signal<number | null>(null);
  protected readonly vista = signal<Vista>('carta');
  protected readonly confirmandoCierre = signal(false);
  protected readonly cerrando = signal(false);
  protected readonly editandoNota = signal<ItemPedido | null>(null);
  protected readonly textoNota = signal('');
  protected readonly NOTAS_RAPIDAS = NOTAS_RAPIDAS;
  /** Con esta cantidad o menos, el botón del plato avisa cuántos quedan. */
  protected readonly POCOS = 5;

  protected readonly titulo = computed(() => this.pedido()?.titulo ?? 'Pedido');
  protected readonly sinMesa = computed(() => !!this.pedido() && this.pedido()!.tipo !== 'MESA');
  protected readonly personas = signal<Persona[]>([]);
  protected readonly NOMBRE_ENTREGA = NOMBRE_ENTREGA;
  protected readonly ENTREGAS: EstadoEntrega[] = ['PREPARANDO', 'LISTO', 'ENTREGADO'];
  protected readonly abierto = computed(() => this.pedido()?.estado === 'ABIERTO');
  protected readonly unidades = computed(() => this.pedido()?.items.reduce((suma, i) => suma + i.cantidad, 0) ?? 0);
  protected readonly categoriaElegida = computed(
    () => this.carta().find((c) => c.id === this.categoriaElegidaId()) ?? this.carta()[0],
  );
  protected readonly busqueda = signal('');
  protected readonly buscando = computed(() => normalizar(this.busqueda()).length > 0);
  /** Con búsqueda: los platos de todas las categorías que coinciden. Sin búsqueda: los de la categoría elegida. */
  protected readonly productosVisibles = computed(() => {
    const texto = normalizar(this.busqueda());
    if (!texto) {
      const categoria = this.categoriaElegida();
      return categoria ? categoria.productos.map((producto) => ({ producto, categoria })) : [];
    }
    return this.carta().flatMap((categoria) =>
      categoria.productos
        .filter((producto) => normalizar(producto.nombre).includes(texto))
        .map((producto) => ({ producto, categoria })),
    );
  });
  protected readonly agregadoRecien = signal<Agregado | null>(null);
  /** Las salsas para elegir con las pastas (productos de las categorías marcadas "Son salsas"). */
  protected readonly salsas = computed(() =>
    this.carta()
      .filter((c) => c.esSalsa)
      .flatMap((c) => c.productos)
      // Primero las que no suman nada (fileto, blanca), después por precio
      .sort((a, b) => a.precio - b.precio || a.nombre.localeCompare(b.nombre)),
  );
  protected readonly eligiendoSalsa = signal<{ producto: Producto; media: boolean } | null>(null);
  private temporizadorAgregado?: ReturnType<typeof setTimeout>;
  private readonly cantidadPorProducto = computed(
    () => new Map(this.pedido()?.items.map((i) => [i.productoId, i.cantidad]) ?? []),
  );

  /** Las modificaciones se mandan de a una, en orden, para que tocar rápido varias veces no mezcle respuestas. */
  private cola: Promise<unknown> = Promise.resolve();
  private pendientes = 0;

  constructor() {
    refrescarCadaRato(() => this.refrescar());
  }

  ngOnInit() {
    this.cargarTodo();
    // La barra de búsqueda y categorías queda pegada justo debajo del encabezado del sistema
    const alto = document.querySelector('header')?.getBoundingClientRect().height ?? 0;
    document.documentElement.style.setProperty('--alto-encabezado', `${Math.round(alto)}px`);
  }

  ngOnDestroy() {
    clearTimeout(this.temporizadorAgregado);
  }

  protected elegirCategoria(id: number) {
    this.categoriaElegidaId.set(id);
    this.busqueda.set('');
  }

  /** El renglón del plato recién agregado, para resaltarlo un momento en el pedido. */
  protected readonly recienId = computed(() => {
    const recien = this.agregadoRecien();
    return recien ? this.itemDe(recien)?.id ?? null : null;
  });

  /** En la compu la ruedita del mouse mueve la fila de categorías de costado (si no entran todas). */
  protected deslizarCategorias(evento: WheelEvent) {
    const fila = evento.currentTarget as HTMLElement;
    if (fila.scrollWidth <= fila.clientWidth || Math.abs(evento.deltaX) > Math.abs(evento.deltaY)) return;
    fila.scrollLeft += evento.deltaY;
    evento.preventDefault();
  }

  /** La línea del pedido (sin nota) donde quedó el plato que se acaba de agregar. */
  protected itemDe(agregado: Agregado) {
    return this.pedido()?.items.find(
      (i) => i.productoId === agregado.productoId && i.media === agregado.media && i.salsaId === agregado.salsaId && !i.nota,
    );
  }

  protected cantidadDe(producto: Producto) {
    return this.cantidadPorProducto().get(producto.id) ?? 0;
  }

  /** Si es una pasta (su categoría pide salsa) primero se elige la salsa. */
  protected agregar(producto: Producto, media = false, categoria?: Categoria) {
    if (categoria?.pideSalsa && this.salsas().length) {
      this.eligiendoSalsa.set({ producto, media });
      return;
    }
    this.cargarPlato(producto, media, null);
  }

  protected elegirSalsa(salsaId: number | null) {
    const eleccion = this.eligiendoSalsa();
    if (!eleccion) return;
    this.eligiendoSalsa.set(null);
    this.cargarPlato(eleccion.producto, eleccion.media, salsaId);
  }

  private cargarPlato(producto: Producto, media: boolean, salsaId: number | null) {
    this.modificar(() => this.api.agregarItem(this.id(), producto.id, 1, media, salsaId));
    const salsa = this.salsas().find((s) => s.id === salsaId);
    clearTimeout(this.temporizadorAgregado);
    this.agregadoRecien.set({
      productoId: producto.id,
      media,
      salsaId,
      nombre: (media ? '½ ' : '') + producto.nombre + (salsa ? ` con ${salsa.nombre}` : ''),
    });
    this.temporizadorAgregado = setTimeout(() => this.agregadoRecien.set(null), SEGUNDOS_PARA_NOTA * 1000);
  }

  /** La media porción sale el 70% (igual que calcula el sistema). */
  protected precioMedia(producto: Producto) {
    return Math.round(producto.precio * 0.7);
  }

  protected cambiar(item: ItemPedido, diferencia: number) {
    this.modificar(() => this.api.cambiarCantidad(this.id(), item.id, item.cantidad + diferencia));
  }

  protected abrirNota(item: ItemPedido) {
    this.textoNota.set(item.nota ?? '');
    this.editandoNota.set(item);
  }

  protected sumarNotaRapida(rapida: string) {
    const actual = this.textoNota().trim();
    this.textoNota.set(actual ? `${actual}, ${rapida.toLowerCase()}` : rapida);
  }

  protected guardarNota(item: ItemPedido, soloUna: boolean) {
    const nota = this.textoNota();
    this.editandoNota.set(null);
    this.modificar(() => this.api.ponerNota(this.id(), item.id, nota, soloUna));
  }

  protected imprimirPrecuenta() {
    abrirTicket(this.id());
  }

  protected imprimirTicket() {
    abrirTicket(this.id());
  }

  protected async marcarFacturado(facturado: boolean) {
    try {
      this.pedido.set(await this.api.marcarFacturado(this.id(), facturado));
    } catch (error) {
      this.avisos.error((error as Error).message);
    }
  }

  /** Cuando una moza le pasa la mesa a otra. */
  protected pasarA(usuarioId: string) {
    this.modificar(() => this.api.pasarA(this.id(), Number(usuarioId)));
  }

  protected async marcarEntrega(estado: EstadoEntrega) {
    const pedido = this.pedido();
    if (estado === 'ENTREGADO' && pedido && pedido.saldo > 0) {
      this.avisos.error('Antes de entregarlo falta cobrar.');
      this.router.navigate(['/pedidos', this.id(), 'cobrar']);
      return;
    }
    this.modificar(() => this.api.marcarEntrega(this.id(), estado));
    if (estado === 'ENTREGADO') {
      this.avisos.ok(`${this.titulo()} entregado`);
      this.router.navigate(['/mesas']);
    }
  }

  protected async cerrar() {
    this.cerrando.set(true);
    await this.cola;
    try {
      const cerrado = await this.api.cerrarPedido(this.id());
      const nombre = this.titulo();
      this.avisos.ok(
        this.sinMesa() ? `${nombre}: cancelado` : cerrado.estado === 'ANULADO' ? `${nombre} liberada` : `${nombre} cerrada`,
      );
      this.router.navigate(['/mesas']);
    } catch (error) {
      this.avisos.error((error as Error).message);
      this.cerrando.set(false);
      this.confirmandoCierre.set(false);
    }
  }

  private modificar(llamada: () => Promise<PedidoDetalle>) {
    this.pendientes++;
    this.cola = this.cola.then(async () => {
      try {
        this.pedido.set(await llamada());
        this.carta.set(await this.api.carta());
      } catch (error) {
        this.avisos.error((error as Error).message);
        await this.refrescar(true);
      } finally {
        this.pendientes--;
      }
    });
  }

  private async cargarTodo() {
    try {
      const [pedido, carta, personas] = await Promise.all([this.api.pedido(this.id()), this.api.carta(), this.api.usuarios()]);
      this.pedido.set(pedido);
      this.carta.set(carta);
      this.personas.set(personas);
      // Una mesa ya cerrada se abre mostrando lo que consumieron (por ejemplo, desde el historial)
      if (pedido.estado !== 'ABIERTO') this.vista.set('cuenta');
    } catch (error) {
      this.avisos.error((error as Error).message);
    }
  }

  /** No pisa la pantalla mientras hay cambios en camino. */
  private async refrescar(forzar = false) {
    if (!forzar && (this.pendientes > 0 || this.cerrando())) return;
    try {
      const [pedido, carta] = await Promise.all([this.api.pedido(this.id()), this.api.carta()]);
      this.pedido.set(pedido);
      this.carta.set(carta);
    } catch {
      // Si falla el refresco automático no molestamos: el próximo lo reintenta.
    }
  }
}
