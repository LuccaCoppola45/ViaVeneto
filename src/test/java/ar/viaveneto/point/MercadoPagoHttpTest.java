package ar.viaveneto.point;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import ar.viaveneto.point.MercadoPago.NuevoCobro;
import ar.viaveneto.point.MercadoPago.Orden;

/** Lo que se le manda a la API de Mercado Pago y cómo se leen sus respuestas (según su documentación). */
class MercadoPagoHttpTest {

	private MockRestServiceServer servidor;
	private MercadoPagoHttp mercadoPago;

	@BeforeEach
	void armar() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
		servidor = MockRestServiceServer.bindTo(builder).build();
		mercadoPago = new MercadoPagoHttp(builder);
	}

	@Test
	void listaLosPoint() {
		servidor.expect(requestTo("https://api.mercadopago.com/terminals/v1/list?limit=50&offset=0"))
				.andExpect(header("Authorization", "Bearer CLAVE"))
				.andRespond(withSuccess("""
						{"data":{"terminals":[{"id":"NEWLAND_N950__N950NCB1","pos_id":1,"store_id":"2",
						"external_pos_id":"CAJA1","operating_mode":"STANDALONE"}]},"paging":{"total":1,"offset":0,"limit":50}}
						""", MediaType.APPLICATION_JSON));

		assertThat(mercadoPago.terminales("CLAVE"))
				.containsExactly(new MercadoPago.Terminal("NEWLAND_N950__N950NCB1", "STANDALONE"));
	}

	@Test
	void pasaElPointAModoIntegrado() {
		servidor.expect(requestTo("https://api.mercadopago.com/terminals/v1/setup"))
				.andExpect(method(HttpMethod.PATCH))
				.andExpect(jsonPath("$.terminals[0].id").value("T1"))
				.andExpect(jsonPath("$.terminals[0].operating_mode").value("PDV"))
				.andRespond(withSuccess("{\"terminals\":[{\"id\":\"T1\",\"operating_mode\":\"PDV\"}]}", MediaType.APPLICATION_JSON));

		mercadoPago.modoIntegrado("CLAVE", "T1");
		servidor.verify();
	}

	@Test
	void creaElCobroConElMontoComoTexto() {
		servidor.expect(requestTo("https://api.mercadopago.com/v1/orders"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("X-Idempotency-Key", Matchers.matchesPattern("[0-9a-f-]{36}")))
				.andExpect(jsonPath("$.type").value("point"))
				.andExpect(jsonPath("$.external_reference").value("VV-5-9"))
				.andExpect(jsonPath("$.expiration_time").value("PT10M"))
				.andExpect(jsonPath("$.transactions.payments[0].amount").value("39600.00"))
				.andExpect(jsonPath("$.config.point.terminal_id").value("T1"))
				.andExpect(jsonPath("$.config.point.print_on_terminal").value("seller_ticket"))
				.andRespond(withSuccess("""
						{"id":"ORD01J","type":"point","status":"created","status_detail":"created",
						"transactions":{"payments":[{"id":"PAY01J","amount":"39600.00","status":"created"}]}}
						""", MediaType.APPLICATION_JSON));

		Orden orden = mercadoPago.crearCobro("CLAVE", new NuevoCobro("T1", "VV-5-9", new BigDecimal("39600"), "Via Veneto · Mesa 4"));
		assertThat(orden.id()).isEqualTo("ORD01J");
		assertThat(orden.estado()).isEqualTo("created");
	}

	@Test
	void leeElEstadoYConQuePago() {
		servidor.expect(requestTo("https://api.mercadopago.com/v1/orders/ORD01J"))
				.andRespond(withSuccess("""
						{"id":"ORD01J","status":"processed","status_detail":"processed",
						"transactions":{"payments":[{"id":"PAY01J","amount":"39600.00","status":"processed",
						"status_detail":"accredited","payment_method":{"id":"debvisa","type":"debit_card","installments":1}}]}}
						""", MediaType.APPLICATION_JSON));

		assertThat(mercadoPago.verCobro("CLAVE", "ORD01J"))
				.isEqualTo(new Orden("ORD01J", "processed", "accredited", "debit_card"));
	}

	@Test
	void cancelaAunqueYaEsteEnLaPantallaDelPoint() {
		servidor.expect(requestTo("https://api.mercadopago.com/v1/orders/ORD01J/cancel"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("x-allow-cancelable-status", "at_terminal"))
				.andRespond(withStatus(HttpStatus.ACCEPTED));
		servidor.expect(requestTo("https://api.mercadopago.com/v1/orders/ORD02/cancel"))
				.andRespond(withStatus(HttpStatus.CONFLICT));

		mercadoPago.cancelarCobro("CLAVE", "ORD01J");
		assertThatCode(() -> mercadoPago.cancelarCobro("CLAVE", "ORD02"))
				.as("si ya no se puede cancelar no es un error").doesNotThrowAnyException();
	}

	@Test
	void unaClaveMalaDaUnMensajeClaro() {
		servidor.expect(requestTo("https://api.mercadopago.com/terminals/v1/list?limit=50&offset=0"))
				.andExpect(headerDoesNotExist("X-Idempotency-Key"))
				.andRespond(withStatus(HttpStatus.UNAUTHORIZED));

		assertThatThrownBy(() -> mercadoPago.terminales("MALA"))
				.isInstanceOf(MercadoPagoException.class).hasMessageContaining("no acepta la clave");
	}

	@Test
	void elMontoVaConDosDecimales() {
		assertThat(MercadoPagoHttp.monto(new BigDecimal("18000"))).isEqualTo("18000.00");
	}
}
