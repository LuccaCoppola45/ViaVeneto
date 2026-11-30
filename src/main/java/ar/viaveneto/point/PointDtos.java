package ar.viaveneto.point;

import java.math.BigDecimal;

import ar.viaveneto.pedido.MedioPago;

public final class PointDtos {

	private PointDtos() {
	}

	/** Si está conectado y a qué Point. La clave no se devuelve nunca. */
	public record Estado(boolean conectado, String terminalId) {
	}

	public record Clave(String accessToken) {
	}

	public record ElegirTerminal(String terminalId) {
	}

	public record NuevoCobro(BigDecimal monto, BigDecimal propina) {
	}

	public record Cobro(Long id, Long pedidoId, CobroPoint.Estado estado, String detalle, BigDecimal monto,
			BigDecimal propina, MedioPago medio) {

		static Cobro de(CobroPoint c) {
			return new Cobro(c.getId(), c.getPedidoId(), c.getEstado(), c.getDetalle(), c.getMonto(), c.getPropina(),
					c.getMedio());
		}
	}
}
