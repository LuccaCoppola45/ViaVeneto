package ar.viaveneto.point;

import ar.viaveneto.comun.ReglaNegocioException;

/** Mercado Pago no respondió o rechazó el pedido. El mensaje se muestra tal cual en pantalla. */
public class MercadoPagoException extends ReglaNegocioException {
	public MercadoPagoException(String mensaje) {
		super(mensaje);
	}
}
