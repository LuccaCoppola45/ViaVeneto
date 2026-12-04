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
      'La lista amarilla son los pedidos que todavía no se facturaron en la registradora.',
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
