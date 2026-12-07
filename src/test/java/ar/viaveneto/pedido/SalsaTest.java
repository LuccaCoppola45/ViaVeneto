package ar.viaveneto.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.carta.CartaDtos.AjusteCategoria;
import ar.viaveneto.carta.CartaDtos.CategoriaForm;
import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaDtos.ProductoForm;
import ar.viaveneto.carta.CartaDtos.ProductoVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.mesa.MesaService;

@SpringBootTest
@Transactional
class SalsaTest {

	@Autowired PedidoService pedidoService;
	@Autowired MesaService mesaService;
	@Autowired CartaService cartaService;

	private ProductoVista sorrentinos;
	private ProductoVista fileto;
	private ProductoVista bolognesa;

	@BeforeEach
	void armarCarta() {
		CategoriaVista pastas = categoria("Pastas");
		cartaService.ajustarCategoria(pastas.id(), new AjusteCategoria(null, true, null));
		sorrentinos = pastas.productos().getFirst();
		CategoriaVista salsas = cartaService.crearCategoria(new CategoriaForm("Salsas para pastas"));
		cartaService.ajustarCategoria(salsas.id(), new AjusteCategoria(null, null, true));
		fileto = cartaService.crearProducto(new ProductoForm("Fileto", BigDecimal.ZERO, salsas.id(), true));
		bolognesa = cartaService.crearProducto(new ProductoForm("Bolognesa", new BigDecimal("9000"), salsas.id(), true));
	}

	@Test
	void laPastaYSuSalsaVanEnUnSoloRenglonConElPrecioSumado() {
		PedidoDetalle pedido = pedidoService.abrirMesa(mesaService.listar().getFirst().id());

		pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(sorrentinos.id(), 1, false, bolognesa.id()));
		pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(sorrentinos.id(), 1, false, bolognesa.id()));
		PedidoDetalle conFileto = pedidoService.agregarItem(pedido.id(),
				new CantidadForm.AgregarItem(sorrentinos.id(), 1, false, fileto.id()));

		assertThat(conFileto.items()).hasSize(2);
		PedidoDetalle.Item conBolognesa = conFileto.items().getFirst();
		assertThat(conBolognesa.nombre()).isEqualTo(sorrentinos.nombre() + " con Bolognesa");
		assertThat(conBolognesa.cantidad()).isEqualTo(2);
		assertThat(conBolognesa.precioUnitario()).isEqualByComparingTo(sorrentinos.precio().add(new BigDecimal("9000")));
		assertThat(conBolognesa.salsaId()).isEqualTo(bolognesa.id());
		PedidoDetalle.Item conFiletoItem = conFileto.items().get(1);
		assertThat(conFiletoItem.nombre()).isEqualTo(sorrentinos.nombre() + " con Fileto");
		assertThat(conFiletoItem.precioUnitario()).isEqualByComparingTo(sorrentinos.precio());
	}

	@Test
	void soloLosPlatosQuePidenSalsaYSoloConSalsasDeLaLista() {
		PedidoDetalle pedido = pedidoService.abrirMesa(mesaService.listar().getFirst().id());
		ProductoVista postre = categoria("Postres").productos().getFirst();

		assertThatThrownBy(() -> pedidoService.agregarItem(pedido.id(),
				new CantidadForm.AgregarItem(postre.id(), 1, false, bolognesa.id())))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no lleva salsa");
		assertThatThrownBy(() -> pedidoService.agregarItem(pedido.id(),
				new CantidadForm.AgregarItem(sorrentinos.id(), 1, false, postre.id())))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no está entre las salsas");
	}

	private CategoriaVista categoria(String nombre) {
		return cartaService.carta(false).stream().filter(c -> c.nombre().equals(nombre)).findFirst().orElseThrow();
	}
}
