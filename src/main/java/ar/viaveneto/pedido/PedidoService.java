package ar.viaveneto.pedido;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.acceso.Usuario;
import ar.viaveneto.acceso.UsuarioRepository;
import ar.viaveneto.caja.CajaService;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.carta.Producto;
import ar.viaveneto.comun.NoEncontradoException;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.mesa.Mesa;
import ar.viaveneto.mesa.MesaRepository;
import ar.viaveneto.stock.StockService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PedidoService {

	private final PedidoRepository pedidos;
	private final MesaRepository mesas;
	private final CartaService cartaService;
	private final CajaService cajaService;
	private final StockService stockService;
	private final UsuarioRepository usuarios;
	private final Clock reloj;

	@Transactional
	public PedidoDetalle abrirMesa(Long mesaId) {
		return abrirMesa(mesaId, null);
	}

	/**
	 * Si la mesa ya estaba abierta devuelve ese pedido en lugar de fallar.
	 * La mesa queda a nombre de quien la abre (como la libreta dividida por moza).
	 */
	@Transactional
	public PedidoDetalle abrirMesa(Long mesaId, Long usuarioId) {
		Mesa mesa = mesas.findByIdParaActualizar(mesaId)
				.filter(Mesa::isActiva)
				.orElseThrow(() -> new NoEncontradoException("No existe esa mesa."));
		Pedido pedido = pedidos.findAbiertoDeMesa(mesaId)
				.orElseGet(() -> pedidos.save(Pedido.deMesa(mesa, usuario(usuarioId), ahora())));
		return PedidoDetalle.de(pedido);
	}

	/** Un pedido para llevar o de Rappi. */
	@Transactional
	public PedidoDetalle abrirSinMesa(CantidadForm.NuevoSinMesa form, Long usuarioId) {
		if (form.tipo() == TipoPedido.MESA) {
			throw new ReglaNegocioException("Los pedidos de mesa se abren tocando la mesa.");
		}
		return PedidoDetalle.de(pedidos.save(Pedido.sinMesa(form.tipo(), form.cliente(), usuario(usuarioId), ahora())));
	}

	/** Todas las mesas y pedidos de un día (y los que sigan abiertos), en el orden en que se abrieron. */
	@Transactional(readOnly = true)
	public List<PedidoHistorial> historial(java.time.LocalDate fecha) {
		return pedidos.findDelDia(fecha.atStartOfDay(), fecha.plusDays(1).atStartOfDay()).stream()
				.map(PedidoHistorial::de)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<PedidoSinMesa> sinMesaEnCurso() {
		return pedidos.findSinMesaEnCurso().stream().map(PedidoSinMesa::de).toList();
	}

	@Transactional
	public PedidoDetalle marcarEntrega(Long pedidoId, CantidadForm.Entrega form) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.marcarEntrega(form.estado());
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle marcarFacturado(Long pedidoId, CantidadForm.Facturado form) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.marcarFacturado(form.facturado());
		return guardar(pedido);
	}

	/** Cuando una moza le pasa la mesa a otra. */
	@Transactional
	public PedidoDetalle pasarA(Long pedidoId, CantidadForm.Atiende form) {
		Pedido pedido = paraActualizar(pedidoId);
		Usuario otra = usuarios.findById(form.usuarioId())
				.filter(Usuario::isActivo)
				.orElseThrow(() -> new NoEncontradoException("No existe esa persona."));
		pedido.pasarA(otra);
		return guardar(pedido);
	}

	@Transactional(readOnly = true)
	public PedidoDetalle ver(Long pedidoId) {
		return PedidoDetalle.de(pedidos.findDetalle(pedidoId)
				.orElseThrow(() -> new NoEncontradoException("No existe ese pedido.")));
	}

	@Transactional
	public PedidoDetalle agregarItem(Long pedidoId, CantidadForm.AgregarItem form) {
		Pedido pedido = paraActualizar(pedidoId);
		Producto producto = cartaService.buscarProducto(form.productoId());
		if (!producto.isActivo()) {
			throw new ReglaNegocioException(producto.getNombre() + " no está disponible en la carta.");
		}
		if (form.esMedia() && !producto.getCategoria().isMediaPorcion()) {
			throw new ReglaNegocioException(producto.getNombre() + " no se sirve en media porción.");
		}
		Producto salsa = form.salsaId() == null ? null : salsaPara(producto, form.salsaId());
		// La media porción descuenta el stock como una entera: mejor que sobre a que falte.
		stockService.consumir(producto, form.cantidad());
		if (salsa != null) {
			stockService.consumir(salsa, form.cantidad());
		}
		pedido.agregar(producto, form.cantidad(), form.esMedia(), salsa);
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle cambiarCantidad(Long pedidoId, Long itemId, CantidadForm.CambiarCantidad form) {
		Pedido pedido = paraActualizar(pedidoId);
		ItemPedido item = pedido.getItems().stream()
				.filter(i -> i.getId().equals(itemId))
				.findFirst()
				.orElseThrow(() -> new NoEncontradoException("Ese producto ya no está en el pedido."));
		int diferencia = form.cantidad() - item.getCantidad();
		Producto producto = item.getProducto();
		Producto salsa = item.getSalsa();
		pedido.cambiarCantidad(itemId, form.cantidad());
		// Si suben la cantidad, descuenta; si la bajan o sacan el plato, el stock vuelve.
		stockService.consumir(producto, diferencia);
		if (salsa != null) {
			stockService.consumir(salsa, diferencia);
		}
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle ponerNota(Long pedidoId, Long itemId, CantidadForm.Nota form) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.ponerNota(itemId, form.nota(), form.soloUna());
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle aplicarDescuento(Long pedidoId, CantidadForm.Descuento form) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.aplicarDescuento(form.porcentaje());
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle acordarTotal(Long pedidoId, CantidadForm.TotalAcordado form) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.acordarTotal(form.monto());
		return guardar(pedido);
	}

	/**
	 * Elimina un pedido cargado por error: devuelve el stock y saca sus pagos de la caja.
	 * No se puede si alguno de sus pagos ya está en un turno cerrado (esa caja ya se contó).
	 */
	@Transactional
	public PedidoDetalle eliminar(Long pedidoId, CantidadForm.Eliminar form) {
		Pedido pedido = paraActualizar(pedidoId);
		if (pedido.getPagos().stream().anyMatch(p -> !p.getTurno().abierto())) {
			throw new ReglaNegocioException("Ese pedido se cobró en un turno de caja que ya se cerró: no se puede eliminar.");
		}
		if (pedido.getEstado() != EstadoPedido.ANULADO) {
			pedido.getItems().forEach(item -> {
				stockService.consumir(item.getProducto(), -item.getCantidad());
				if (item.getSalsa() != null) {
					stockService.consumir(item.getSalsa(), -item.getCantidad());
				}
			});
		}
		pedido.eliminar(form == null ? null : form.motivo(), ahora());
		return guardar(pedido);
	}

	/** Registra un pago en el turno de caja abierto (si no hay ninguno, lo abre solo). */
	@Transactional
	public PedidoDetalle cobrar(Long pedidoId, CantidadForm.Cobro form) {
		return cobrar(pedidoId, form, null);
	}

	@Transactional
	public PedidoDetalle cobrar(Long pedidoId, CantidadForm.Cobro form, String quienCobra) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.cobrar(cajaService.turnoParaCobrar(quienCobra), form.medio(), form.monto(), form.propina(), form.recibido(),
				ahora());
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle anularPago(Long pedidoId, Long pagoId) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.anularPago(pagoId);
		return guardar(pedido);
	}

	@Transactional
	public PedidoDetalle cerrar(Long pedidoId) {
		Pedido pedido = paraActualizar(pedidoId);
		pedido.cerrar(ahora());
		return guardar(pedido);
	}

	/** La salsa tiene que ser de una categoría de salsas y el plato de una que pida salsa (las pastas). */
	private Producto salsaPara(Producto plato, Long salsaId) {
		if (!plato.getCategoria().isPideSalsa()) {
			throw new ReglaNegocioException(plato.getNombre() + " no lleva salsa para elegir.");
		}
		Producto salsa = cartaService.buscarProducto(salsaId);
		if (!salsa.getCategoria().isEsSalsa() || !salsa.isActivo()) {
			throw new ReglaNegocioException(salsa.getNombre() + " no está entre las salsas para elegir.");
		}
		return salsa;
	}

	private Usuario usuario(Long usuarioId) {
		return usuarioId == null ? null : usuarios.findById(usuarioId).orElse(null);
	}

	private Pedido paraActualizar(Long pedidoId) {
		return pedidos.findByIdParaActualizar(pedidoId)
				.orElseThrow(() -> new NoEncontradoException("No existe ese pedido."));
	}

	/** saveAndFlush para que los ítems nuevos tengan id en la respuesta. */
	private PedidoDetalle guardar(Pedido pedido) {
		return PedidoDetalle.de(pedidos.saveAndFlush(pedido));
	}

	private LocalDateTime ahora() {
		return LocalDateTime.now(reloj);
	}
}
