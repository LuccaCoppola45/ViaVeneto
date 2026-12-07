/** Lo que explica el botón "?" de cada pantalla. Frases cortas, como se lo diría alguien del local. */
export const AYUDA = {
  mesas: {
    titulo: 'Mesas',
    lineas: [
      'Arriba elegís el sector: planta baja, arriba, cerramiento o afuera.',
      'Las mesas verdes están libres y las rojas ocupadas. Tocá una mesa para abrirla o para ver su pedido.',
      '"👤 Mis mesas" muestra solo las que atendés vos.',
      'A la derecha (o abajo en el celular) están los pedidos para llevar y los de Rappi.',
      'Para juntar o separar mesas usá "🪑 Juntar o separar mesas".',
    ],
  },
  pedido: {
    titulo: 'Cargar el pedido',
    lineas: [
      'Tocá un plato para sumarlo. Cada toque suma uno.',
      'Si la categoría lo permite, el botón "½" de abajo carga media porción (sale el 70%).',
      'Al tocar una pasta te pregunta con qué salsa: queda todo en un renglón ("Sorrentinos con Bolognesa") con el precio sumado.',
      'Con "🔎 Buscar plato" lo encontrás sin buscar por categoría: no hace falta poner tildes.',
      'Después de agregar un plato aparece "📝 Agregar nota" por unos segundos, para pedidos como "sin cebolla".',
      'En "Pedido" ves todo lo cargado: con − y + cambiás cantidades y con "+ Nota" anotás algo para la cocina.',
      'Cuando terminan de comer: "Precuenta" para mostrarles cuánto es, o "Cobrar".',
    ],
  },
  cobro: {
    titulo: 'Cobrar',
    lineas: [
      'A la izquierda está la cuenta: cuánto consumieron, el descuento y cuánto falta cobrar.',
      'Descuento: "10% efectivo", o poné cualquier porcentaje en "Otro %" y tocá Aplicar. "Sin" lo saca.',
      'Para cobrar un total a elección ("se lo dejo en $45.000"), ponelo en "Cobrar otro total" y tocá Aplicar.',
      'Si pagan todo junto, elegí con qué pagan y tocá Cobrar.',
      'Para dividir la cuenta: "Partes iguales" o "Cada uno lo suyo", y cobrás de a una persona.',
      'Con efectivo, tocá el billete con el que pagan y el sistema te dice el vuelto.',
      'Con 📲 Point el monto va solo al Point de Mercado Pago y el pago se anota solo.',
      'Cuando no falta nada, la mesa se cierra sola. Acordate de facturar en la registradora.',
    ],
  },
  caja: {
    titulo: 'Caja',
    lineas: [
      'Muestra cuánto entró en el turno, separado por efectivo, débito, crédito, transferencia y Rappi.',
      'La caja se abre sola con el primer cobro. Si querés, la abrís antes con "Abrir caja" poniendo el cambio que hay en el cajón.',
      'Al terminar, tocá "Cerrar turno", contá el efectivo del cajón y ponelo: te dice si sobra o falta.',
      'Las propinas se muestran aparte porque no son venta.',
      'Si sacan plata del cajón para pagar algo (hielo, pan), anotalo en "Gastos": se resta de lo que tiene que haber.',
      'La lista amarilla son los pedidos que todavía no se facturaron en la registradora.',
      'Si la caja no cierra, "📋 Historial de mesas" muestra todas las mesas del día para encontrar la que falta.',
    ],
  },
  stock: {
    titulo: 'Stock',
    lineas: [
      'Son las cosas que se compran: bebidas, carne, papas, etc.',
      'Cuando llega mercadería, tocá "+ Llegó" y poné cuánto entró.',
      'Si contaste y no coincide, tocá "Conté" y poné lo que hay de verdad.',
      'Si algo baja del mínimo aparece ⚠️ en el menú de arriba.',
      'Un plato con receta descuenta sus ingredientes al cargarlo; si falta algo, no deja cargarlo.',
    ],
  },
  carta: {
    titulo: 'Carta y mesas',
    lineas: [
      'Acá cambiás precios y nombres: tocá el campo, cambialo y apretá Guardar.',
      '"No se vende" lo saca de la pantalla de pedidos sin borrarlo.',
      'En cada categoría: "Media porción" habilita el botón ½ y las flechas ▲ ▼ cambian el orden.',
      '"Pide salsa" (en Pastas) hace que al cargar se elija la salsa; "Son salsas" marca las categorías que se ofrecen para elegir.',
      'Abajo agregás mesas, las personas que usan el sistema (cada una con su PIN) y conectás el Point.',
    ],
  },
  salon: {
    titulo: 'Acomodar salón',
    lineas: [
      'Arrastrá las mesas y las cosas del local (puerta, barra, escalera) a su lugar.',
      'Tocá una mesa y usá ↻ para ponerla vertical u horizontal.',
      'Cuando quede como el local, tocá "Guardar cambios".',
    ],
  },
  historial: {
    titulo: 'Historial de mesas',
    lineas: [
      'Muestra todas las mesas y pedidos del día, numerados en el orden en que se abrieron.',
      'Sirve para repasarlas contra el cuaderno cuando la caja no cierra.',
      'En rojo están las que quedaron sin cobrar. "Sin facturar" son las cobradas que falta pasar por la registradora.',
      'Tocá una mesa para ver qué consumió, cómo pagó o para volver a imprimir el ticket.',
      'Si un pedido se cargó por error (una mesa repetida), con 🗑️ lo eliminás: deja de contar en la caja. No se puede si la caja donde se cobró ya se cerró.',
      'Con ‹ y › o el calendario mirás otros días. Las que siguen abiertas de días anteriores aparecen siempre.',
    ],
  },
  resumen: {
    titulo: 'Resumen',
    lineas: [
      'Muestra cómo le fue al negocio en el período que elijas: hoy, la semana, este mes o el mes pasado.',
      '"Ventas" es lo que se cobró, ya con descuentos y sin propinas.',
      'Abajo ves cada día, con qué pagaron, cuánto atendió cada persona y qué platos salen más y menos.',
      'Los platos que casi no salen son buenos candidatos para sacar de la carta o promocionar.',
    ],
  },
} as const satisfies Record<string, { titulo: string; lineas: readonly string[] }>;

export type PantallaConAyuda = keyof typeof AYUDA;
