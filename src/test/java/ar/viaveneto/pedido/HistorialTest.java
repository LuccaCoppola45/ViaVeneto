package ar.viaveneto.pedido;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.ViaVenetoApplication;
import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.mesa.MesaService;

@SpringBootTest
@Transactional
class HistorialTest {

	@Autowired PedidoService pedidoService;
	@Autowired MesaService mesaService;
	@Autowired CartaService cartaService;

	@Test
	void muestraCadaMesaDelDiaConSuEstadoYComoPagaron() {
		Long milanesa = cartaService.carta(true).stream().map(CategoriaVista::productos).flatMap(List::stream)
				.filter(p -> p.nombre().startsWith("Milanesa")).findFirst().orElseThrow().id();

		// Cobrada dividiendo la cuenta en efectivo y débito
		PedidoDetalle cobrada = pedidoService.abrirMesa(mesaService.listar().get(0).id());
		PedidoDetalle conAlgo = pedidoService.agregarItem(cobrada.id(), new CantidadForm.AgregarItem(milanesa, 2));
		BigDecimal mitad = conAlgo.total().divide(BigDecimal.TWO);
		pedidoService.cobrar(cobrada.id(), new CantidadForm.Cobro(MedioPago.EFECTIVO, mitad, new BigDecimal("500"), null));
		pedidoService.cobrar(cobrada.id(), new CantidadForm.Cobro(MedioPago.DEBITO, mitad, BigDecimal.ZERO, null));

		// La que se olvidaron de cobrar
		PedidoDetalle abierta = pedidoService.abrirMesa(mesaService.listar().get(1).id());
		pedidoService.agregarItem(abierta.id(), new CantidadForm.AgregarItem(milanesa, 1));

		// Abierta por error y liberada sin consumo
		PedidoDetalle liberada = pedidoService.abrirMesa(mesaService.listar().get(2).id());
		pedidoService.cerrar(liberada.id());

		List<PedidoHistorial> historial = pedidoService.historial(LocalDate.now(ViaVenetoApplication.ZONA_ARGENTINA));

		assertThat(historial).extracting(PedidoHistorial::id).containsExactly(cobrada.id(), abierta.id(), liberada.id());
		assertThat(historial.get(0).estado()).isEqualTo(EstadoPedido.CERRADO);
		assertThat(historial.get(0).medios()).containsExactly(MedioPago.EFECTIVO, MedioPago.DEBITO);
		assertThat(historial.get(0).propinas()).isEqualByComparingTo("500");
		assertThat(historial.get(0).saldo()).isEqualByComparingTo("0");
		assertThat(historial.get(1).estado()).isEqualTo(EstadoPedido.ABIERTO);
		assertThat(historial.get(1).saldo()).isPositive();
		assertThat(historial.get(2).estado()).isEqualTo(EstadoPedido.ANULADO);
	}

	@Test
	void otroDiaNoTraeLoCobradoDeHoyPeroSiLoQueQuedoAbierto() {
		Long milanesa = cartaService.carta(true).stream().map(CategoriaVista::productos).flatMap(List::stream)
				.filter(p -> p.nombre().startsWith("Milanesa")).findFirst().orElseThrow().id();
		PedidoDetalle abierta = pedidoService.abrirMesa(mesaService.listar().get(0).id());
		pedidoService.agregarItem(abierta.id(), new CantidadForm.AgregarItem(milanesa, 1));

		List<PedidoHistorial> deAyer = pedidoService.historial(LocalDate.now(ViaVenetoApplication.ZONA_ARGENTINA).minusDays(1));

		assertThat(deAyer).extracting(PedidoHistorial::id).containsExactly(abierta.id());
	}
}
