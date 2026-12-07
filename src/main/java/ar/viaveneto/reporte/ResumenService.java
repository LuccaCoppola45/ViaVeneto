package ar.viaveneto.reporte;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.pedido.ItemPedido;
import ar.viaveneto.pedido.MedioPago;
import ar.viaveneto.pedido.Pago;
import ar.viaveneto.pedido.Pedido;
import ar.viaveneto.pedido.PedidoRepository;
import ar.viaveneto.pedido.TipoPedido;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ResumenService {

	private static final int CUANTOS_PLATOS = 10;
	private static final int MAXIMO_DIAS = 400;
	private static final String SIN_ASIGNAR = "Sin asignar";

	private final PedidoRepository pedidos;
	private final CartaService cartaService;
	private final ar.viaveneto.caja.GastoRepository gastos;

	@Transactional(readOnly = true)
	public Resumen entre(LocalDate desde, LocalDate hasta) {
		if (desde == null || hasta == null || hasta.isBefore(desde)) {
			throw new ReglaNegocioException("Elegí un período válido: la fecha de inicio va antes que la de fin.");
		}
		if (ChronoUnit.DAYS.between(desde, hasta) > MAXIMO_DIAS) {
			throw new ReglaNegocioException("Elegí un período de hasta un año.");
		}
		List<Pedido> cerrados = pedidos.findCerradosEntre(desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay());

		BigDecimal ventas = BigDecimal.ZERO;
		BigDecimal descuentos = BigDecimal.ZERO;
		BigDecimal propinas = BigDecimal.ZERO;
		Map<LocalDate, Acumulado> porDia = new LinkedHashMap<>();
		for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
			porDia.put(d, new Acumulado());
		}
		Map<TipoPedido, Acumulado> porTipo = new EnumMap<>(TipoPedido.class);
		Map<MedioPago, BigDecimal> porMedio = new EnumMap<>(MedioPago.class);
		Map<String, Acumulado> porPersona = new LinkedHashMap<>();
		Map<String, PlatoAcumulado> platos = new LinkedHashMap<>();

		for (Pedido pedido : cerrados) {
			BigDecimal total = pedido.total();
			BigDecimal propina = pedido.getPagos().stream().map(Pago::getPropina).reduce(BigDecimal.ZERO, BigDecimal::add);
			ventas = ventas.add(total);
			descuentos = descuentos.add(pedido.descuento());
			propinas = propinas.add(propina);
			porDia.get(pedido.getCerradoEn().toLocalDate()).sumar(total, BigDecimal.ZERO);
			porTipo.computeIfAbsent(pedido.getTipo(), t -> new Acumulado()).sumar(total, BigDecimal.ZERO);
			String persona = pedido.getAtiende() == null ? SIN_ASIGNAR : pedido.getAtiende().getNombre();
			porPersona.computeIfAbsent(persona, p -> new Acumulado()).sumar(total, propina);
			for (Pago pago : pedido.getPagos()) {
				porMedio.merge(pago.getMedio(), pago.getMonto(), BigDecimal::add);
			}
			for (ItemPedido item : pedido.getItems()) {
				platos.computeIfAbsent(item.getNombre(), n -> new PlatoAcumulado()).sumar(item.getCantidad(), item.subtotal());
			}
		}

		List<Resumen.Gasto> listaGastos = gastos.findEntre(desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay()).stream()
				.map(g -> new Resumen.Gasto(g.getFecha(), g.getDescripcion(), g.getMonto(), g.getQuien()))
				.toList();
		BigDecimal totalGastos = listaGastos.stream().map(Resumen.Gasto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);

		int cantidad = cerrados.size();
		return new Resumen(desde, hasta, ventas, cantidad,
				cantidad == 0 ? BigDecimal.ZERO : ventas.divide(BigDecimal.valueOf(cantidad), 0, RoundingMode.HALF_UP),
				descuentos, propinas, totalGastos, listaGastos,
				porDia.entrySet().stream().map(e -> new Resumen.Dia(e.getKey(), e.getValue().ventas, e.getValue().pedidos)).toList(),
				porTipo.entrySet().stream().map(e -> new Resumen.PorTipo(e.getKey(), e.getValue().ventas, e.getValue().pedidos)).toList(),
				porMedio.entrySet().stream().map(e -> new Resumen.PorMedio(e.getKey(), e.getValue())).toList(),
				porPersona.entrySet().stream()
						.map(e -> new Resumen.Persona(e.getKey(), e.getValue().pedidos, e.getValue().ventas, e.getValue().propinas))
						.sorted(Comparator.comparing(Resumen.Persona::ventas).reversed())
						.toList(),
				masVendidos(platos),
				menosVendidos(platos));
	}

	private static List<Resumen.Plato> masVendidos(Map<String, PlatoAcumulado> platos) {
		return platos.entrySet().stream()
				.map(e -> new Resumen.Plato(e.getKey(), e.getValue().unidades, e.getValue().importe))
				.sorted(Comparator.comparingInt(Resumen.Plato::unidades).reversed().thenComparing(Resumen.Plato::nombre))
				.limit(CUANTOS_PLATOS)
				.toList();
	}

	/** Los de la carta que menos salieron, incluidos los que no se vendieron nunca en el período. */
	private List<Resumen.Plato> menosVendidos(Map<String, PlatoAcumulado> platos) {
		List<Resumen.Plato> todos = new ArrayList<>();
		for (CategoriaVista categoria : cartaService.carta(true)) {
			categoria.productos().forEach(p -> {
				PlatoAcumulado vendido = platos.get(p.nombre());
				todos.add(vendido == null ? new Resumen.Plato(p.nombre(), 0, BigDecimal.ZERO)
						: new Resumen.Plato(p.nombre(), vendido.unidades, vendido.importe));
			});
		}
		return todos.stream()
				.sorted(Comparator.comparingInt(Resumen.Plato::unidades).thenComparing(Resumen.Plato::nombre))
				.limit(CUANTOS_PLATOS)
				.toList();
	}

	private static final class Acumulado {
		private BigDecimal ventas = BigDecimal.ZERO;
		private BigDecimal propinas = BigDecimal.ZERO;
		private int pedidos;

		void sumar(BigDecimal venta, BigDecimal propina) {
			ventas = ventas.add(venta);
			propinas = propinas.add(propina);
			pedidos++;
		}
	}

	private static final class PlatoAcumulado {
		private int unidades;
		private BigDecimal importe = BigDecimal.ZERO;

		void sumar(int cantidad, BigDecimal subtotal) {
			unidades += cantidad;
			importe = importe.add(subtotal);
		}
	}
}
