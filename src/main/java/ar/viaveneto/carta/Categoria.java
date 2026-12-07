package ar.viaveneto.carta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
public class Categoria {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 60)
	private String nombre;

	/** Posición en la que aparece en la pantalla de pedidos. */
	@Column(nullable = false)
	private int orden;

	/** Si sus platos se pueden pedir en media porción (al 70% del precio). */
	@Column(nullable = false, columnDefinition = "boolean default false not null")
	private boolean mediaPorcion;

	/** Si al cargar uno de sus platos hay que elegir la salsa (las pastas). */
	@Column(nullable = false, columnDefinition = "boolean default false not null")
	private boolean pideSalsa;

	/** Si sus productos son las salsas que se ofrecen para elegir. */
	@Column(nullable = false, columnDefinition = "boolean default false not null")
	private boolean esSalsa;

	public Categoria(String nombre, int orden) {
		this.nombre = nombre;
		this.orden = orden;
	}

	void permitirMediaPorcion(boolean permitir) {
		this.mediaPorcion = permitir;
	}

	void ajustarSalsas(Boolean pideSalsa, Boolean esSalsa) {
		if (pideSalsa != null) {
			this.pideSalsa = pideSalsa;
		}
		if (esSalsa != null) {
			this.esSalsa = esSalsa;
		}
	}

	void ubicarEn(int orden) {
		this.orden = orden;
	}
}
