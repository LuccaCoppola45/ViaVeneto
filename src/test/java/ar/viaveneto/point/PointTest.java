package ar.viaveneto.point;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

import ar.viaveneto.carta.CartaDtos.CategoriaVista;
import ar.viaveneto.carta.CartaService;
import ar.viaveneto.comun.ReglaNegocioException;
import ar.viaveneto.mesa.MesaService;
import ar.viaveneto.pedido.CantidadForm;
import ar.viaveneto.pedido.EstadoPedido;
import ar.viaveneto.pedido.MedioPago;
import ar.viaveneto.pedido.PedidoDetalle;
import ar.viaveneto.pedido.PedidoService;
import ar.viaveneto.point.MercadoPago.Orden;
import ar.viaveneto.point.MercadoPago.Terminal;

@SpringBootTest
@Transactional
class PointTest {

	private static final String POINT = "NEWLAND_N950__N950NCB123456789";

	@Autowired PointService pointService;
	@Autowired PedidoService pedidoService;
	@Autowired MesaService mesaService;
	@Autowired CartaService cartaService;
	@Autowired MercadoPagoFalso mercadoPago;

	@BeforeEach
	void conectar() {
		mercadoPago.reiniciar();
		pointService.conectar("APP_USR-clave");
		pointService.elegirTerminal(POINT);
	}

	@Test
	void alElegirElPointLoPasaAModoIntegrado() {
		assertThat(mercadoPago.integrados).containsExactly(POINT);
		assertThat(pointService.estado()).isEqualTo(new PointDtos.Estado(true, POINT));
	}

	@Test
	void mandaElMontoConLaPropinaYAlAprobarseAnotaElPagoYCierraLaMesa() {
		PedidoDetalle pedido = mesaConMilanesas(2); // 36.000

		PointDtos.Cobro cobro = pointService.iniciar(pedido.id(), new BigDecimal("36000"), new BigDecimal("3600"), "Romi");
		assertThat(cobro.estado()).isEqualTo(CobroPoint.Estado.ESPERANDO);
		assertThat(mercadoPago.ultimoCobro.monto()).isEqualByComparingTo("39600");
		assertThat(mercadoPago.ultimoCobro.terminalId()).isEqualTo(POINT);
		assertThat(pointService.enCurso(pedido.id())).isPresent();

		mercadoPago.estado("at_terminal", null, null);
		assertThat(pointService.consultar(cobro.id()).estado()).isEqualTo(CobroPoint.Estado.ESPERANDO);

		mercadoPago.estado("processed", "accredited", "credit_card");
		PointDtos.Cobro aprobado = pointService.consultar(cobro.id());
		assertThat(aprobado.estado()).isEqualTo(CobroPoint.Estado.APROBADO);
		assertThat(aprobado.medio()).isEqualTo(MedioPago.CREDITO);

		PedidoDetalle cobrado = pedidoService.ver(pedido.id());
		assertThat(cobrado.estado()).isEqualTo(EstadoPedido.CERRADO);
		assertThat(cobrado.pagos()).singleElement().satisfies(p -> {
			assertThat(p.medio()).isEqualTo(MedioPago.CREDITO);
			assertThat(p.monto()).isEqualByComparingTo("36000");
			assertThat(p.propina()).isEqualByComparingTo("3600");
		});

		// Si otra pantalla vuelve a preguntar, no se anota dos veces
		pointService.consultar(cobro.id());
		assertThat(pedidoService.ver(pedido.id()).pagos()).hasSize(1);
		assertThat(pointService.enCurso(pedido.id())).isEmpty();
	}

	@Test
	void unPagoRechazadoNoSeAnotaYDiceElMotivo() {
		PedidoDetalle pedido = mesaConMilanesas(1);
		PointDtos.Cobro cobro = pointService.iniciar(pedido.id(), new BigDecimal("18000"), BigDecimal.ZERO, "Romi");

		mercadoPago.estado("failed", "insufficient_amount", null);
		PointDtos.Cobro rechazado = pointService.consultar(cobro.id());

		assertThat(rechazado.estado()).isEqualTo(CobroPoint.Estado.RECHAZADO);
		assertThat(rechazado.detalle()).contains("no tiene saldo suficiente");
		assertThat(pedidoService.ver(pedido.id()).pagos()).isEmpty();
	}

	@Test
	void sePuedeCancelarMientrasEspera() {
		PedidoDetalle pedido = mesaConMilanesas(1);
		PointDtos.Cobro cobro = pointService.iniciar(pedido.id(), new BigDecimal("18000"), BigDecimal.ZERO, "Romi");

		mercadoPago.alCancelar = "canceled";
		PointDtos.Cobro cancelado = pointService.cancelar(cobro.id());

		assertThat(mercadoPago.cancelados).containsExactly(mercadoPago.ultimaOrden);
		assertThat(cancelado.estado()).isEqualTo(CobroPoint.Estado.CANCELADO);
		assertThat(pedidoService.ver(pedido.id()).pagos()).isEmpty();
	}

	@Test
	void elPointAtiendeUnCobroALaVez() {
		PedidoDetalle mesa = mesaConMilanesas(1);
		pointService.iniciar(mesa.id(), new BigDecimal("18000"), BigDecimal.ZERO, "Romi");

		assertThatThrownBy(() -> pointService.iniciar(mesa.id(), new BigDecimal("18000"), BigDecimal.ZERO, "Romi"))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Ya hay un cobro esperando");
	}

	@Test
	void noDejaMandarMasDeLoQueFalta() {
		PedidoDetalle pedido = mesaConMilanesas(1);
		assertThatThrownBy(() -> pointService.iniciar(pedido.id(), new BigDecimal("20000"), BigDecimal.ZERO, "Romi"))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("más de lo que falta");
		assertThat(mercadoPago.ultimoCobro).isNull();
	}

	@Test
	void siMientrasTantoSeCobroEnEfectivoQuedaParaRevisar() {
		PedidoDetalle pedido = mesaConMilanesas(1);
		PointDtos.Cobro cobro = pointService.iniciar(pedido.id(), new BigDecimal("18000"), BigDecimal.ZERO, "Romi");
		pedidoService.cobrar(pedido.id(),
				new CantidadForm.Cobro(MedioPago.EFECTIVO, new BigDecimal("18000"), BigDecimal.ZERO, null));

		mercadoPago.estado("processed", "accredited", "debit_card");
		PointDtos.Cobro revisar = pointService.consultar(cobro.id());

		assertThat(revisar.estado()).isEqualTo(CobroPoint.Estado.REVISAR);
		assertThat(revisar.detalle()).contains("ya no debía eso");
		assertThat(pedidoService.ver(pedido.id()).pagos()).hasSize(1);
	}

	@Test
	void sinConectarElPointNoSePuedeCobrar() {
		pointService.desconectar();
		PedidoDetalle pedido = mesaConMilanesas(1);

		assertThatThrownBy(() -> pointService.iniciar(pedido.id(), new BigDecimal("18000"), BigDecimal.ZERO, "Romi"))
				.isInstanceOf(ReglaNegocioException.class).hasMessageContaining("conectá el Point");
		assertThat(pointService.estado().conectado()).isFalse();
	}

	@Test
	void conQrSeAnotaComoTransferencia() {
		assertThat(PointService.medioDe("qr")).isEqualTo(MedioPago.TRANSFERENCIA);
		assertThat(PointService.medioDe("debit_card")).isEqualTo(MedioPago.DEBITO);
	}

	private PedidoDetalle mesaConMilanesas(int cantidad) {
		PedidoDetalle pedido = pedidoService.abrirMesa(mesaService.listar().getFirst().id());
		Long milanesa = cartaService.carta(true).stream()
				.map(CategoriaVista::productos)
				.flatMap(List::stream)
				.filter(p -> p.nombre().startsWith("Milanesa"))
				.findFirst().orElseThrow().id();
		return pedidoService.agregarItem(pedido.id(), new CantidadForm.AgregarItem(milanesa, cantidad));
	}

	/** Mercado Pago de mentira: guarda lo que se le pidió y responde lo que el test le diga. */
	static class MercadoPagoFalso implements MercadoPago {
		final List<String> integrados = new ArrayList<>();
		final List<String> cancelados = new ArrayList<>();
		final Map<String, Orden> ordenes = new HashMap<>();
		NuevoCobro ultimoCobro;
		String ultimaOrden;
		String alCancelar;
		private int numero;

		void reiniciar() {
			integrados.clear();
			cancelados.clear();
			ordenes.clear();
			ultimoCobro = null;
			ultimaOrden = null;
			alCancelar = null;
		}

		void estado(String estado, String detalle, String tipoDePago) {
			ordenes.put(ultimaOrden, new Orden(ultimaOrden, estado, detalle, tipoDePago));
		}

		@Override
		public List<Terminal> terminales(String clave) {
			return List.of(new Terminal(POINT, integrados.contains(POINT) ? "PDV" : "STANDALONE"));
		}

		@Override
		public void modoIntegrado(String clave, String terminalId) {
			integrados.add(terminalId);
		}

		@Override
		public Orden crearCobro(String clave, NuevoCobro cobro) {
			ultimoCobro = cobro;
			ultimaOrden = "ORD" + (++numero);
			Orden orden = new Orden(ultimaOrden, "created", "created", null);
			ordenes.put(ultimaOrden, orden);
			return orden;
		}

		@Override
		public Orden verCobro(String clave, String ordenId) {
			return ordenes.get(ordenId);
		}

		@Override
		public void cancelarCobro(String clave, String ordenId) {
			cancelados.add(ordenId);
			if (alCancelar != null) {
				ordenes.put(ordenId, new Orden(ordenId, alCancelar, "canceled_by_api", null));
			}
		}
	}

	@TestConfiguration
	static class Config {
		@Bean
		@Primary
		MercadoPagoFalso mercadoPagoFalso() {
			return new MercadoPagoFalso();
		}
	}
}
