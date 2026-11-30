package ar.viaveneto.point;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.caja.CajaService;
import ar.viaveneto.comun.NoEncontradoException;
import ar.viaveneto.comun.Plata;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.pedido.EstadoPedido;
import ar.viaveneto.pedido.MedioPago;
import ar.viaveneto.pedido.Pedido;
import ar.viaveneto.pedido.PedidoRepository;
import ar.viaveneto.pedido.TipoPedido;
import ar.viaveneto.point.MercadoPago.Orden;
import ar.viaveneto.point.MercadoPago.Terminal;
import lombok.RequiredArgsConstructor;

/** Cobrar con el Point de Mercado Pago: el monto aparece solo en el Point y el pago se anota solo. */
@Service
@RequiredArgsConstructor
public class PointService {

	private final ConfigPointRepository configs;
	private final CobroPointRepository cobros;
	private final PedidoRepository pedidos;
	private final CajaService cajaService;
	private final MercadoPago mercadoPago;
	private final Clock reloj;

	// ---------- Configuración ----------

	@Transactional(readOnly = true)
	public PointDtos.Estado estado() {
		return configs.findById(ConfigPoint.UNICA)
				.map(c -> new PointDtos.Estado(c.getClave() != null, c.getTerminalId()))
				.orElse(new PointDtos.Estado(false, null));
	}

	/** Guarda la clave si Mercado Pago la acepta, y devuelve los Point de la cuenta para elegir uno. */
	@Transactional
	public List<Terminal> conectar(String clave) {
		String limpia = clave == null ? "" : clave.trim();
		if (limpia.isEmpty()) {
			throw new ReglaNegocioException("Pegá el Access Token de Mercado Pago.");
		}
		List<Terminal> terminales = mercadoPago.terminales(limpia);
		ConfigPoint config = configs.findById(ConfigPoint.UNICA).orElseGet(() -> new ConfigPoint(limpia));
		config.cambiarClave(limpia);
		configs.save(config);
		return terminales;
	}

	@Transactional(readOnly = true)
	public List<Terminal> terminales() {
		return mercadoPago.terminales(clave());
	}

	/** Elige el Point y, si hace falta, lo pasa a modo integrado. */
	@Transactional
	public PointDtos.Estado elegirTerminal(String terminalId) {
		if (terminalId == null || terminalId.isBlank()) {
			throw new ReglaNegocioException("Elegí un Point.");
		}
		ConfigPoint config = configConClave();
		Optional<Terminal> terminal = mercadoPago.terminales(config.getClave()).stream()
				.filter(t -> t.id().equals(terminalId.trim())).findFirst();
		// Un Point que no está en la lista solo se acepta para probar con el Point virtual de Mercado Pago
		if (terminal.isPresent() && !terminal.get().integrado()) {
			mercadoPago.modoIntegrado(config.getClave(), terminalId.trim());
		}
		config.elegirTerminal(terminalId.trim());
		return estado();
	}

	@Transactional
	public void desconectar() {
		configs.deleteById(ConfigPoint.UNICA);
	}

	// ---------- Cobrar ----------

	@Transactional
	public PointDtos.Cobro iniciar(Long pedidoId, BigDecimal monto, BigDecimal propina, String quienCobra) {
		ConfigPoint config = configs.findById(ConfigPoint.UNICA).filter(ConfigPoint::listo)
				.orElseThrow(() -> new ReglaNegocioException("Primero conectá el Point en Carta y mesas → Point."));
		Pedido pedido = pedidos.findByIdParaActualizar(pedidoId)
				.orElseThrow(() -> new NoEncontradoException("No existe ese pedido."));
		BigDecimal aCobrar = Plata.redondear(monto == null ? BigDecimal.ZERO : monto);
		BigDecimal laPropina = Plata.redondear(propina == null ? BigDecimal.ZERO : propina);
		validarQueSePuedeCobrar(pedido, aCobrar, laPropina);
		cobros.findFirstByEstadoOrderByIdDesc(CobroPoint.Estado.ESPERANDO).ifPresent(otro -> {
			throw new ReglaNegocioException(otro.getPedidoId().equals(pedidoId)
					? "Ya hay un cobro esperando en el Point para este pedido."
					: "El Point está esperando otro cobro. Esperá que termine o cancelalo.");
		});

		CobroPoint cobro = cobros.save(new CobroPoint(pedidoId, aCobrar, laPropina, quienCobra, ahora()));
		Orden orden = mercadoPago.crearCobro(config.getClave(), new MercadoPago.NuevoCobro(config.getTerminalId(),
				"VV-" + pedidoId + "-" + cobro.getId(), cobro.total(), "Via Veneto · " + pedido.titulo()));
		cobro.enviado(orden.id());
		return PointDtos.Cobro.de(cobro);
	}

	/** Le pregunta a Mercado Pago cómo va el cobro. Cuando se aprobó, anota el pago en el pedido. */
	@Transactional
	public PointDtos.Cobro consultar(Long cobroId) {
		CobroPoint cobro = cobroParaActualizar(cobroId);
		if (!cobro.esperando()) {
			return PointDtos.Cobro.de(cobro);
		}
		Orden orden = mercadoPago.verCobro(clave(), cobro.getOrdenId());
		switch (orden.estado() == null ? "" : orden.estado()) {
			case "processed" -> registrarPago(cobro, orden);
			case "failed" -> cobro.terminar(CobroPoint.Estado.RECHAZADO, motivoDeRechazo(orden.detalle()));
			case "canceled" -> cobro.terminar(CobroPoint.Estado.CANCELADO, "Se canceló el cobro.");
			case "expired" -> cobro.terminar(CobroPoint.Estado.VENCIDO, "Pasaron 10 minutos y no se pagó.");
			case "refunded" -> cobro.terminar(CobroPoint.Estado.CANCELADO, "El pago se devolvió.");
			case "action_required" -> cobro.terminar(CobroPoint.Estado.REVISAR,
					"El Point pide confirmar algo en su pantalla. Fijate en la app de Mercado Pago si el pago entró: "
							+ "si entró, cargalo a mano como débito o crédito.");
			default -> {
				// created / at_terminal: el cliente todavía no pagó
			}
		}
		return PointDtos.Cobro.de(cobro);
	}

	@Transactional
	public PointDtos.Cobro cancelar(Long cobroId) {
		CobroPoint cobro = cobroParaActualizar(cobroId);
		if (!cobro.esperando()) {
			return PointDtos.Cobro.de(cobro);
		}
		mercadoPago.cancelarCobro(clave(), cobro.getOrdenId());
		cobro.avisar("Cancelando… Si el cliente ya pagó, el pago se anota igual.");
		return consultar(cobroId);
	}

	/** El cobro que sigue esperando en el Point para este pedido (si se recarga la pantalla). */
	@Transactional(readOnly = true)
	public Optional<PointDtos.Cobro> enCurso(Long pedidoId) {
		return cobros.findFirstByPedidoIdAndEstadoOrderByIdDesc(pedidoId, CobroPoint.Estado.ESPERANDO)
				.map(PointDtos.Cobro::de);
	}

	// ---------- Internos ----------

	private void registrarPago(CobroPoint cobro, Orden orden) {
		MedioPago medio = medioDe(orden.tipoDePago());
		Pedido pedido = pedidos.findByIdParaActualizar(cobro.getPedidoId()).orElse(null);
		if (pedido == null || pedido.getEstado() != EstadoPedido.ABIERTO || cobro.getMonto().compareTo(pedido.saldo()) > 0) {
			cobro.terminar(CobroPoint.Estado.REVISAR, "El Point cobró " + Plata.formato(cobro.total())
					+ ", pero el pedido ya no debía eso (¿se cobró por otro lado?). Revisá los pagos y, si sobra, devolvelo desde Mercado Pago.");
			return;
		}
		try {
			pedido.cobrar(cajaService.turnoParaCobrar(cobro.getQuienCobra()), medio, cobro.getMonto(), cobro.getPropina(),
					null, ahora());
			pedidos.saveAndFlush(pedido);
			cobro.aprobado(medio);
		} catch (ReglaNegocioException e) {
			cobro.terminar(CobroPoint.Estado.REVISAR, "El Point cobró " + Plata.formato(cobro.total())
					+ " pero no se pudo anotar: " + e.getMessage());
		}
	}

	private static void validarQueSePuedeCobrar(Pedido pedido, BigDecimal monto, BigDecimal propina) {
		if (pedido.getEstado() != EstadoPedido.ABIERTO) {
			throw new ReglaNegocioException("Este pedido ya está cerrado.");
		}
		if (pedido.getTipo() == TipoPedido.DELIVERY) {
			throw new ReglaNegocioException("Los pedidos de Rappi se cobran con Rappi.");
		}
		if (pedido.cantidadDeUnidades() == 0) {
			throw new ReglaNegocioException("La mesa no tiene nada cargado para cobrar.");
		}
		if (monto.signum() <= 0) {
			throw new ReglaNegocioException("Poné cuánto paga.");
		}
		if (propina.signum() < 0) {
			throw new ReglaNegocioException("La propina no puede ser negativa.");
		}
		if (monto.compareTo(pedido.saldo()) > 0) {
			throw new ReglaNegocioException("Está pagando más de lo que falta (" + Plata.formato(pedido.saldo()) + ").");
		}
	}

	/** Débito y crédito como siempre; si pagó con QR desde el celular va con las transferencias / QR. */
	static MedioPago medioDe(String tipoDePago) {
		if ("credit_card".equals(tipoDePago)) {
			return MedioPago.CREDITO;
		}
		if ("qr".equals(tipoDePago) || "account_money".equals(tipoDePago)) {
			return MedioPago.TRANSFERENCIA;
		}
		return MedioPago.DEBITO;
	}

	private static String motivoDeRechazo(String detalle) {
		String motivo = switch (detalle == null ? "" : detalle) {
			case "insufficient_amount" -> "la tarjeta no tiene saldo suficiente";
			case "rejected_by_issuer", "card_disabled", "required_call_for_authorize" -> "el banco de la tarjeta lo rechazó";
			case "bad_filled_card_data" -> "los datos de la tarjeta no son válidos";
			case "high_risk", "rejected_high_risk" -> "Mercado Pago lo rechazó por seguridad";
			case "max_attempts_exceeded" -> "se hicieron demasiados intentos";
			case "invalid_installments" -> "las cuotas no son válidas";
			default -> null;
		};
		return motivo == null ? "El pago fue rechazado. Probá con otra tarjeta o cobrá de otra forma."
				: "El pago fue rechazado: " + motivo + ". Probá con otra tarjeta o cobrá de otra forma.";
	}

	private CobroPoint cobroParaActualizar(Long cobroId) {
		return cobros.findByIdParaActualizar(cobroId)
				.orElseThrow(() -> new NoEncontradoException("No existe ese cobro."));
	}

	private ConfigPoint configConClave() {
		return configs.findById(ConfigPoint.UNICA).filter(c -> c.getClave() != null)
				.orElseThrow(() -> new ReglaNegocioException("Primero pegá el Access Token de Mercado Pago."));
	}

	private String clave() {
		return configConClave().getClave();
	}

	private LocalDateTime ahora() {
		return LocalDateTime.now(reloj);
	}
}
