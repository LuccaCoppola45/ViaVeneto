package ar.viaveneto.caja;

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
import ar.viaveneto.caja.CajaDtos.CerrarTurno;
import ar.viaveneto.caja.CajaDtos.NuevoGasto;
import ar.viaveneto.caja.CajaDtos.TurnoVista;
import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.mesa.MesaService;
import ar.viaveneto.pedido.CantidadForm;
import ar.viaveneto.pedido.EstadoPedido;
import ar.viaveneto.pedido.MedioPago;
import ar.viaveneto.pedido.PedidoDetalle;
import ar.viaveneto.pedido.PedidoService;
import ar.viaveneto.reporte.ResumenService;

@SpringBootTest
@Transactional
class GastosYAjustesTest {

	@Autowired CajaService cajaService;
	@Autowired PedidoService pedidoService;
	@Autowired MesaService mesaService;
	@Autowired CartaService cartaService;
	@Autowired ResumenService resumenService;

	@Test
	void unGastoSeRestaDelEfectivoQueTendriaQueHaberYSaleEnElResumen() {
		PedidoDetalle mesa = mesaConMilanesas(1); // 18.000
		pedidoService.cobrar(mesa.id(), cobro(MedioPago.EFECTIVO, mesa.total()));

		TurnoVista conGasto = cajaService.anotarGasto(new NuevoGasto("Bolsa de hielo", new BigDecimal("3500")), "Mamá");

		assertThat(conGasto.gastos()).singleElement().satisfies(g -> {
			assertThat(g.descripcion()).isEqualTo("Bolsa de hielo");
			assertThat(g.quien()).isEqualTo("Mamá");
		});
		assertThat(conGasto.totalGastos()).isEqualByComparingTo("3500");
		assertThat(conGasto.efectivoEsperado())
				.isEqualByComparingTo(conGasto.fondoInicial().add(mesa.total()).subtract(new BigDecimal("3500")));

		LocalDate hoy = LocalDate.now(ViaVenetoApplication.ZONA_ARGENTINA);
		assertThat(resumenService.entre(hoy, hoy).gastos()).isEqualByComparingTo("3500");

		// Se puede borrar mientras el turno sigue abierto, pero no después de cerrarlo
		TurnoVista sinGasto = cajaService.borrarGasto(conGasto.gastos().getFirst().id());
		assertThat(sinGasto.gastos()).isEmpty();
		TurnoVista otroGasto = cajaService.anotarGasto(new NuevoGasto("Pan", new BigDecimal("2000")), "Mamá");
		cajaService.cerrar(otroGasto.id(), new CerrarTurno(otroGasto.efectivoEsperado(), null));
		assertThatThrownBy(() -> cajaService.borrarGasto(otroGasto.gastos().getFirst().id()))
				.isInstanceOf(ReglaNegocioException.class);
	}

	@Test
	void sePuedeCobrarUnTotalAEleccionYLaDiferenciaQuedaComoDescuento() {
		PedidoDetalle mesa = mesaConMilanesas(2); // 36.000

		PedidoDetalle acordado = pedidoService.acordarTotal(mesa.id(), new CantidadForm.TotalAcordado(new BigDecimal("30000")));

		assertThat(acordado.total()).isEqualByComparingTo("30000");
		assertThat(acordado.descuento()).isEqualByComparingTo("6000");
		assertThat(acordado.montoAcordado()).isEqualByComparingTo("30000");
		assertThatThrownBy(() -> pedidoService.acordarTotal(mesa.id(), new CantidadForm.TotalAcordado(new BigDecimal("40000"))))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("agregá al pedido");

		// Poner un porcentaje lo reemplaza, y sacarlo vuelve a lo consumido
		assertThat(pedidoService.aplicarDescuento(mesa.id(), new CantidadForm.Descuento(10)).total()).isEqualByComparingTo("32400");
		assertThat(pedidoService.acordarTotal(mesa.id(), new CantidadForm.TotalAcordado(null)).total()).isEqualByComparingTo("32400");

		PedidoDetalle cobrado = pedidoService.cobrar(mesa.id(), cobro(MedioPago.DEBITO, new BigDecimal("32400")));
		assertThat(cobrado.estado()).isEqualTo(EstadoPedido.CERRADO);
	}

	@Test
	void unPedidoHechoSinQuererSeEliminaYDejaDeContarEnLaCaja() {
		PedidoDetalle mesa = mesaConMilanesas(1);
		pedidoService.cobrar(mesa.id(), cobro(MedioPago.EFECTIVO, mesa.total()));
		BigDecimal antes = cajaService.caja().turnoAbierto().resumen().ventas();

		PedidoDetalle eliminado = pedidoService.eliminar(mesa.id(), new CantidadForm.Eliminar("Mesa repetida"));

		assertThat(eliminado.estado()).isEqualTo(EstadoPedido.ANULADO);
		assertThat(eliminado.motivoEliminado()).isEqualTo("Mesa repetida");
		assertThat(eliminado.pagos()).isEmpty();
		assertThat(cajaService.caja().turnoAbierto().resumen().ventas()).isEqualByComparingTo(antes.subtract(mesa.total()));
	}

	@Test
	void noSeEliminaSiLaCajaDondeSeCobroYaSeCerro() {
		PedidoDetalle mesa = mesaConMilanesas(1);
		pedidoService.cobrar(mesa.id(), cobro(MedioPago.EFECTIVO, mesa.total()));
		TurnoVista turno = cajaService.caja().turnoAbierto();
		cajaService.cerrar(turno.id(), new CerrarTurno(turno.efectivoEsperado(), null));

		assertThatThrownBy(() -> pedidoService.eliminar(mesa.id(), new CantidadForm.Eliminar(null)))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("ya se cerró");
	}

	private PedidoDetalle mesaConMilanesas(int cantidad) {
		PedidoDetalle pedido = pedidoService.abrirMesa(mesaService.listar().getFirst().id());
		Long milanesa = cartaService.carta(true).stream().map(CategoriaVista::productos).flatMap(List::stream)
				.filter(p -> p.nombre().startsWith("Milanesa")).findFirst().orElseThrow().id();
		return pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(milanesa, cantidad));
	}

	private static CantidadForm.Cobro cobro(MedioPago medio, BigDecimal monto) {
		return new CantidadForm.Cobro(medio, monto, BigDecimal.ZERO, null);
	}
}
