package ar.viaveneto.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.carta.CartaDtos.AjusteCategoria;
import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaDtos.ProductoVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.mesa.MesaService;

@SpringBootTest
@Transactional
class MediaPorcionTest {

	@Autowired PedidoService pedidoService;
	@Autowired MesaService mesaService;
	@Autowired CartaService cartaService;

	@Test
	void laMediaSaleElSetentaPorCientoYVaEnSuPropiaLinea() {
		CategoriaVista pastas = categoria("Pastas");
		cartaService.ajustarCategoria(pastas.id(), new AjusteCategoria(true, null, null));
		ProductoVista sorrentinos = pastas.productos().getFirst();
		PedidoDetalle pedido = pedidoService.abrirMesa(mesaService.listar().getFirst().id());

		pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(sorrentinos.id(), 1));
		pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(sorrentinos.id(), 1, true));
		PedidoDetalle conDos = pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(sorrentinos.id(), 1, true));

		assertThat(conDos.items()).hasSize(2);
		PedidoDetalle.Item media = conDos.items().stream().filter(PedidoDetalle.Item::media).findFirst().orElseThrow();
		assertThat(media.nombre()).isEqualTo("½ " + sorrentinos.nombre());
		assertThat(media.cantidad()).isEqualTo(2);
		assertThat(media.precioUnitario()).isEqualByComparingTo(sorrentinos.precio().multiply(new java.math.BigDecimal("0.7")));
		assertThat(conDos.subtotal()).isEqualByComparingTo(sorrentinos.precio().multiply(new java.math.BigDecimal("2.4")));
	}

	@Test
	void soloEnLasCategoriasQueLoPermiten() {
		ProductoVista postre = categoria("Postres").productos().getFirst();
		PedidoDetalle pedido = pedidoService.abrirMesa(mesaService.listar().getFirst().id());

		assertThatThrownBy(() -> pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(postre.id(), 1, true)))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no se sirve en media porción");
	}

	@Test
	void lasCategoriasSeOrdenanSubiendoYBajando() {
		List<String> antes = nombres();
		String segunda = antes.get(1);

		cartaService.moverCategoria(categoria(segunda).id(), -1);
		assertThat(nombres().getFirst()).isEqualTo(segunda);

		cartaService.moverCategoria(categoria(segunda).id(), +1);
		assertThat(nombres()).isEqualTo(antes);

		cartaService.moverCategoria(categoria(antes.getFirst()).id(), -1);
		assertThat(nombres()).as("la primera no puede subir más").isEqualTo(antes);
	}

	private List<String> nombres() {
		return cartaService.carta(false).stream().map(CategoriaVista::nombre).toList();
	}

	private CategoriaVista categoria(String nombre) {
		return cartaService.carta(false).stream().filter(c -> c.nombre().equals(nombre)).findFirst().orElseThrow();
	}
}
