package ar.viaveneto.point;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que Via Veneto le pide a Mercado Pago para cobrar con el Point (API de Orders, modo PDV).
 * Los errores llegan como {@link MercadoPagoException} con un mensaje para mostrar en pantalla.
 */
public interface MercadoPago {

	/** Los Point de la cuenta. Sirve también para comprobar que la clave anda. */
	List<Terminal> terminales(String clave);

	/** Pasa el Point a modo integrado (PDV) para que reciba los cobros desde el sistema. */
	void modoIntegrado(String clave, String terminalId);

	/** Manda el monto al Point. */
	Orden crearCobro(String clave, NuevoCobro cobro);

	Orden verCobro(String clave, String ordenId);

	/** Pide cancelar un cobro que todavía no se pagó. Si ya no se puede, no hace nada. */
	void cancelarCobro(String clave, String ordenId);

	record Terminal(String id, String modo) {
		public boolean integrado() {
			return "PDV".equals(modo);
		}
	}

	record NuevoCobro(String terminalId, String referencia, BigDecimal monto, String descripcion) {
	}

	/**
	 * @param estado      created, at_terminal, processed, failed, canceled, expired, action_required, refunded
	 * @param tipoDePago  debit_card, credit_card o qr (cuando ya se pagó)
	 */
	record Orden(String id, String estado, String detalle, String tipoDePago) {
	}
}
