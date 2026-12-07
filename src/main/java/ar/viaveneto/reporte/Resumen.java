package ar.viaveneto.reporte;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import ar.viaveneto.pedido.MedioPago;
import ar.viaveneto.pedido.TipoPedido;

/**
 * Cómo le fue al negocio entre dos fechas. "Ventas" es lo cobrado de los pedidos cerrados en ese
 * período, ya con los descuentos y sin las propinas.
 */
public record Resumen(
		LocalDate desde,
		LocalDate hasta,
		BigDecimal ventas,
		int pedidos,
		BigDecimal ticketPromedio,
		BigDecimal descuentos,
		BigDecimal propinas,
		/** Lo que se sacó del cajón para pagar cosas (hielo, pan…). */
		BigDecimal gastos,
		List<Gasto> listaGastos,
		List<Dia> porDia,
		List<PorTipo> porTipo,
		List<PorMedio> porMedio,
		List<Persona> porPersona,
		List<Plato> masVendidos,
		List<Plato> menosVendidos) {

	public record Gasto(java.time.LocalDateTime fecha, String descripcion, BigDecimal monto, String quien) {
	}

	public record Dia(LocalDate fecha, BigDecimal ventas, int pedidos) {
	}

	public record PorTipo(TipoPedido tipo, BigDecimal ventas, int pedidos) {
	}

	public record PorMedio(MedioPago medio, BigDecimal monto) {
	}

	/** Lo que atendió cada moza: los pedidos que tenía a su nombre al cerrarse. */
	public record Persona(String nombre, int pedidos, BigDecimal ventas, BigDecimal propinas) {
	}

	public record Plato(String nombre, int unidades, BigDecimal importe) {
	}
}
