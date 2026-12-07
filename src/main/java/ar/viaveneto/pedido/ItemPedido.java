package ar.viaveneto.pedido;

import java.math.BigDecimal;

import ar.viaveneto.comun.Plata;

import ar.viaveneto.carta.Producto;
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

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItemPedido {

	public static final int LARGO_NOTA = 80;
	/** La media porción (o la pizza chica) sale el 70% del precio. */
	public static final int PORCENTAJE_MEDIA = 70;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Pedido pedido;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Producto producto;

	/** Nombre y precio se copian al cargar: si después cambia la carta, el pedido no se modifica. */
	@Column(nullable = false, length = 80)
	private String nombre;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal precioUnitario;

	@Column(nullable = false)
	private int cantidad;

	@Column(nullable = false, columnDefinition = "boolean default false not null")
	private boolean media;

	/** La salsa elegida para el plato (pastas): va en el mismo renglón y suma su precio. */
	@ManyToOne(fetch = FetchType.LAZY)
	private Producto salsa;

	/** Pedido especial para la cocina: "sin cebolla", "jugosa"… */
	@Column(length = LARGO_NOTA)
	private String nota;

	ItemPedido(Pedido pedido, Producto producto, int cantidad, boolean media, Producto salsa) {
		this.pedido = pedido;
		this.producto = producto;
		this.media = media;
		this.salsa = salsa;
		String base = (media ? "½ " : "") + producto.getNombre();
		this.nombre = recortar(salsa == null ? base : base + " con " + salsa.getNombre());
		BigDecimal precio = media ? Plata.porcentaje(producto.getPrecio(), PORCENTAJE_MEDIA) : producto.getPrecio();
		this.precioUnitario = salsa == null ? precio : precio.add(salsa.getPrecio());
		this.cantidad = cantidad;
	}

	/** Mismo plato, misma porción y misma salsa: se pueden sumar en un renglón. */
	boolean esIgualA(Producto otroProducto, boolean otraMedia, Producto otraSalsa) {
		return producto.getId().equals(otroProducto.getId()) && media == otraMedia
				&& java.util.Objects.equals(salsaId(), otraSalsa == null ? null : otraSalsa.getId());
	}

	public Long salsaId() {
		return salsa == null ? null : salsa.getId();
	}

	private static String recortar(String nombre) {
		return nombre.length() <= 80 ? nombre : nombre.substring(0, 80);
	}

	/** Una línea nueva igual a otra (mismo precio) pero con su propia nota. */
	ItemPedido(ItemPedido original, int cantidad, String nota) {
		this.pedido = original.pedido;
		this.producto = original.producto;
		this.media = original.media;
		this.salsa = original.salsa;
		this.nombre = original.nombre;
		this.precioUnitario = original.precioUnitario;
		this.cantidad = cantidad;
		this.nota = nota;
	}

	boolean esDelMismoProducto(ItemPedido otro) {
		return esIgualA(otro.producto, otro.media, otro.salsa);
	}

	boolean tieneNota(String otra) {
		return nota == null ? otra == null : nota.equals(otra);
	}

	void cambiarCantidad(int cantidad) {
		this.cantidad = cantidad;
	}

	void ponerNota(String nota) {
		this.nota = nota;
	}

	public BigDecimal subtotal() {
		return precioUnitario.multiply(BigDecimal.valueOf(cantidad));
	}
}
