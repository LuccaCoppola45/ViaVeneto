package ar.viaveneto.pedido;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Un renglón del historial del día: para repasar mesa por mesa al cerrar la caja y encontrar
 * la que no cierra (una que quedó abierta, un pago mal anotado, una que no se facturó).
 */
public record PedidoHistorial(
		Long id,
		TipoPedido tipo,
		String titulo,
		EstadoPedido estado,
		String atiendeNombre,
		LocalDateTime abiertoEn,
		LocalDateTime cerradoEn,
		int unidades,
		BigDecimal total,
		BigDecimal pagado,
		BigDecimal saldo,
		BigDecimal propinas,
		int descuentoPorcentaje,
		boolean facturado,
		/** Con qué pagaron, sin repetir (ej. EFECTIVO y DEBITO si dividieron). */
		List<MedioPago> medios,
		BigDecimal montoAcordado,
		String motivoEliminado) {

	static PedidoHistorial de(Pedido p) {
		return new PedidoHistorial(p.getId(), p.getTipo(), p.titulo(), p.getEstado(),
				p.getAtiende() == null ? null : p.getAtiende().getNombre(), p.getAbiertoEn(), p.getCerradoEn(),
				p.cantidadDeUnidades(), p.total(), p.pagado(), p.saldo(),
				p.getPagos().stream().map(Pago::getPropina).reduce(BigDecimal.ZERO, BigDecimal::add),
				p.getDescuentoPorcentaje(), p.isFacturado(),
				p.getPagos().stream().map(Pago::getMedio).distinct().toList(), p.getMontoAcordado(), p.getMotivoEliminado());
	}
}
