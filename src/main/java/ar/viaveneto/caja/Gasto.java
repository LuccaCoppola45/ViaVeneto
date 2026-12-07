package ar.viaveneto.caja;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Plata que se sacó del cajón para pagar algo (una bolsa de hielo, el pan): se resta del efectivo esperado. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Gasto {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Turno turno;

	@Column(nullable = false, length = 80)
	private String descripcion;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal monto;

	@Column(nullable = false)
	private LocalDateTime fecha;

	@Column(length = 40)
	private String quien;

	Gasto(Turno turno, String descripcion, BigDecimal monto, LocalDateTime fecha, String quien) {
		this.turno = turno;
		this.descripcion = descripcion.trim();
		this.monto = monto;
		this.fecha = fecha;
		this.quien = quien;
	}
}
