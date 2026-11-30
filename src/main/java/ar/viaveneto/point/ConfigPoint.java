package ar.viaveneto.point;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** La conexión con Mercado Pago. Hay una sola fila (id 1). La clave nunca sale del servidor. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ConfigPoint {

	static final long UNICA = 1L;

	@Id
	private Long id;

	/** Access Token de producción de la aplicación de Mercado Pago del negocio. */
	@Column(length = 300)
	private String clave;

	/** El Point al que se mandan los cobros (ej. NEWLAND_N950__N950NCB123456789). */
	@Column(length = 120)
	private String terminalId;

	ConfigPoint(String clave) {
		this.id = UNICA;
		this.clave = clave;
	}

	void cambiarClave(String clave) {
		this.clave = clave;
	}

	void elegirTerminal(String terminalId) {
		this.terminalId = terminalId;
	}

	boolean listo() {
		return clave != null && terminalId != null;
	}
}
