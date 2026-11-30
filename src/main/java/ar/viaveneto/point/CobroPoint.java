package ar.viaveneto.point;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import ar.viaveneto.pedido.MedioPago;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Un intento de cobro mandado al Point. Mientras está ESPERANDO, el sistema le pregunta a
 * Mercado Pago cómo va; cuando se aprueba, se anota el pago en el pedido.
 */
@Entity
@Table(indexes = @Index(name = "idx_cobro_point_estado", columnList = "estado"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CobroPoint {

	public enum Estado {
		ESPERANDO, APROBADO, RECHAZADO, CANCELADO, VENCIDO,
		/** Pasó algo raro (el Point pide confirmar, o cobró y la mesa ya no debía eso): hay que mirarlo. */
		REVISAR
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long pedidoId;

	/** Lo que cancela de la cuenta (sin la propina). */
	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal monto;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal propina;

	@Column(length = 80)
	private String quienCobra;

	/** El id de la orden en Mercado Pago (ORD...). */
	@Column(length = 80)
	private String ordenId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 15)
	private Estado estado;

	/** Para mostrar en pantalla: por qué se rechazó, qué hay que revisar, etc. */
	@Column(length = 300)
	private String detalle;

	/** Con qué terminó pagando (débito, crédito o QR) cuando se aprueba. */
	@Enumerated(EnumType.STRING)
	@Column(length = 15)
	private MedioPago medio;

	@Column(nullable = false)
	private LocalDateTime creadoEn;

	CobroPoint(Long pedidoId, BigDecimal monto, BigDecimal propina, String quienCobra, LocalDateTime ahora) {
		this.pedidoId = pedidoId;
		this.monto = monto;
		this.propina = propina;
		this.quienCobra = quienCobra;
		this.estado = Estado.ESPERANDO;
		this.creadoEn = ahora;
	}

	BigDecimal total() {
		return monto.add(propina);
	}

	boolean esperando() {
		return estado == Estado.ESPERANDO;
	}

	void enviado(String ordenId) {
		this.ordenId = ordenId;
	}

	void aprobado(MedioPago medio) {
		this.estado = Estado.APROBADO;
		this.medio = medio;
		this.detalle = null;
	}

	void terminar(Estado estado, String detalle) {
		this.estado = estado;
		this.detalle = detalle;
	}

	void avisar(String detalle) {
		this.detalle = detalle;
	}
}
