package ar.viaveneto.reporte;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.ViaVenetoApplication;
import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaDtos.ProductoVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.mesa.MesaService;
import ar.viaveneto.pedido.CantidadForm;
import ar.viaveneto.pedido.MedioPago;
import ar.viaveneto.pedido.PedidoDetalle;
import ar.viaveneto.pedido.PedidoService;

@SpringBootTest
@Transactional
class ResumenTest {

	@Autowired ResumenService resumenService;
	@Autowired PedidoService pedidoService;
	@Autowired MesaService mesaService;
	@Autowired CartaService cartaService;

	@Test
	void sumaLoCobradoConDescuentosPropinasMediosYPlatos() {
		LocalDate hoy = LocalDate.now(ViaVenetoApplication.ZONA_ARGENTINA);
		ProductoVista milanesa = producto("Milanesa");
		ProductoVista tiramisu = producto("Tiramisú");

		PedidoDetalle mesa1 = pedidoService.abrirMesa(mesaService.listar().get(0).id());
		pedidoService.agregarItem(mesa1.id(), new CantidadForm.AgregarItem(milanesa.id(), 2));
		PedidoDetalle conDescuento = pedidoService.aplicarDescuento(mesa1.id(), new CantidadForm.Descuento(10));
		pedidoService.cobrar(mesa1.id(), new CantidadForm.Cobro(MedioPago.EFECTIVO, conDescuento.total(), new BigDecimal("1000"), null));

		PedidoDetalle mesa2 = pedidoService.abrirMesa(mesaService.listar().get(1).id());
		PedidoDetalle conPostre = pedidoService.agregarItem(mesa2.id(), new CantidadForm.AgregarItem(tiramisu.id(), 1));
		pedidoService.cobrar(mesa2.id(), new CantidadForm.Cobro(MedioPago.DEBITO, conPostre.total(), BigDecimal.ZERO, null));

		// Una mesa abierta sin cobrar no cuenta
		PedidoDetalle abierta = pedidoService.abrirMesa(mesaService.listar().get(2).id());
		pedidoService.agregarItem(abierta.id(), new CantidadForm.AgregarItem(milanesa.id(), 5));

		Resumen resumen = resumenService.entre(hoy.minusDays(6), hoy);

		BigDecimal esperado = conDescuento.total().add(conPostre.total());
		assertThat(resumen.pedidos()).isEqualTo(2);
		assertThat(resumen.ventas()).isEqualByComparingTo(esperado);
		assertThat(resumen.descuentos()).isEqualByComparingTo(conDescuento.descuento());
		assertThat(resumen.propinas()).isEqualByComparingTo("1000");
		assertThat(resumen.porDia()).hasSize(7);
		assertThat(resumen.porDia().getLast().fecha()).isEqualTo(hoy);
		assertThat(resumen.porDia().getLast().pedidos()).isEqualTo(2);
		assertThat(resumen.porMedio()).extracting(Resumen.PorMedio::medio)
				.containsExactlyInAnyOrder(MedioPago.EFECTIVO, MedioPago.DEBITO);
		assertThat(resumen.masVendidos().getFirst().nombre()).isEqualTo(milanesa.nombre());
		assertThat(resumen.masVendidos().getFirst().unidades()).isEqualTo(2);
		assertThat(resumen.menosVendidos().getFirst().unidades()).as("aparecen los que no se vendieron").isZero();
		assertThat(resumen.porPersona()).singleElement().satisfies(p -> {
			assertThat(p.pedidos()).isEqualTo(2);
			assertThat(p.propinas()).isEqualByComparingTo("1000");
		});
	}

	@Test
	void unPeriodoAlRevesNoSePuede() {
		LocalDate hoy = LocalDate.now();
		assertThatThrownBy(() -> resumenService.entre(hoy, hoy.minusDays(1))).isInstanceOf(ReglaNegocioException.class);
	}

	private ProductoVista producto(String empiezaCon) {
		return cartaService.carta(true).stream()
				.map(CategoriaVista::productos)
				.flatMap(List::stream)
				.filter(p -> p.nombre().startsWith(empiezaCon))
				.findFirst().orElseThrow();
	}
}
