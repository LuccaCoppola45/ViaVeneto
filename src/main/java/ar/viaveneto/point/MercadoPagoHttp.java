package ar.viaveneto.point;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Llama a la API de Mercado Pago (https://api.mercadopago.com). */
@Component
class MercadoPagoHttp implements MercadoPago {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
	};
	/** Si en 10 minutos nadie pagó, el cobro vence y el Point queda libre. */
	private static final String VENCE_EN = "PT10M";

	private final RestClient http;

	@Autowired
	MercadoPagoHttp(@Value("${viaveneto.mercadopago.url:https://api.mercadopago.com}") String url) {
		this(RestClient.builder().baseUrl(url).requestFactory(fabrica()));
	}

	/** Manda los pedidos con su largo (sin "chunked") y no se queda colgado si Mercado Pago no contesta. */
	private static ClientHttpRequestFactory fabrica() {
		HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		JdkClientHttpRequestFactory jdk = new JdkClientHttpRequestFactory(cliente);
		jdk.setReadTimeout(Duration.ofSeconds(20));
		return new BufferingClientHttpRequestFactory(jdk);
	}

	MercadoPagoHttp(RestClient.Builder builder) {
		this.http = builder.defaultHeader(HttpHeaders.USER_AGENT, "ViaVeneto").build();
	}

	@Override
	public List<Terminal> terminales(String clave) {
		Map<String, Object> respuesta = llamar(() -> http.get()
				.uri("/terminals/v1/list?limit=50&offset=0")
				.headers(h -> h.setBearerAuth(clave))
				.retrieve().body(JSON));
		List<Map<String, Object>> terminales = lista(mapa(respuesta, "data"), "terminals");
		return terminales.stream().map(t -> new Terminal(texto(t, "id"), texto(t, "operating_mode"))).toList();
	}

	@Override
	public void modoIntegrado(String clave, String terminalId) {
		Map<String, Object> cuerpo = Map.of("terminals", List.of(Map.of("id", terminalId, "operating_mode", "PDV")));
		llamar(() -> http.patch()
				.uri("/terminals/v1/setup")
				.headers(h -> h.setBearerAuth(clave))
				.contentType(MediaType.APPLICATION_JSON)
				.body(cuerpo)
				.retrieve().toBodilessEntity());
	}

	@Override
	public Orden crearCobro(String clave, NuevoCobro cobro) {
		Map<String, Object> cuerpo = Map.of(
				"type", "point",
				"external_reference", cobro.referencia(),
				"expiration_time", VENCE_EN,
				"description", cobro.descripcion(),
				"transactions", Map.of("payments", List.of(Map.of("amount", monto(cobro.monto())))),
				"config", Map.of("point", Map.of("terminal_id", cobro.terminalId(), "print_on_terminal", "seller_ticket")));
		Map<String, Object> respuesta = llamar(() -> http.post()
				.uri("/v1/orders")
				.headers(h -> {
					h.setBearerAuth(clave);
					h.set("X-Idempotency-Key", UUID.randomUUID().toString());
				})
				.contentType(MediaType.APPLICATION_JSON)
				.body(cuerpo)
				.retrieve().body(JSON));
		return orden(respuesta);
	}

	@Override
	public Orden verCobro(String clave, String ordenId) {
		return orden(llamar(() -> http.get()
				.uri("/v1/orders/{id}", ordenId)
				.headers(h -> h.setBearerAuth(clave))
				.retrieve().body(JSON)));
	}

	@Override
	public void cancelarCobro(String clave, String ordenId) {
		try {
			http.post()
					.uri("/v1/orders/{id}/cancel", ordenId)
					.headers(h -> {
						h.setBearerAuth(clave);
						h.set("X-Idempotency-Key", UUID.randomUUID().toString());
						// Sin esto Mercado Pago no deja cancelar un cobro que ya está en la pantalla del Point
						h.set("x-allow-cancelable-status", "at_terminal");
					})
					.contentType(MediaType.APPLICATION_JSON)
					.retrieve().toBodilessEntity();
		} catch (RestClientResponseException e) {
			if (e.getStatusCode().value() != 409) {
				throw traducir(e);
			}
			// 409: ya se pagó, venció o se canceló. El próximo "ver" dice cómo terminó.
		} catch (ResourceAccessException e) {
			throw sinConexion();
		}
	}

	// ---------- Respuestas ----------

	private static Orden orden(Map<String, Object> json) {
		List<Map<String, Object>> pagos = lista(mapa(json, "transactions"), "payments");
		Map<String, Object> pago = pagos.isEmpty() ? Map.of() : pagos.get(0);
		String detalle = texto(pago, "status_detail");
		return new Orden(texto(json, "id"), texto(json, "status"),
				detalle != null ? detalle : texto(json, "status_detail"),
				texto(mapa(pago, "payment_method"), "type"));
	}

	/** Mercado Pago quiere el monto como texto con dos decimales: "18000.00". */
	static String monto(BigDecimal monto) {
		return monto.setScale(2, RoundingMode.HALF_UP).toPlainString();
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> mapa(Map<String, Object> json, String campo) {
		Object valor = json == null ? null : json.get(campo);
		return valor instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> lista(Map<String, Object> json, String campo) {
		Object valor = json.get(campo);
		return valor instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
	}

	private static String texto(Map<String, Object> json, String campo) {
		Object valor = json.get(campo);
		return valor == null ? null : valor.toString();
	}

	// ---------- Errores ----------

	private static <T> T llamar(java.util.function.Supplier<T> llamada) {
		try {
			return llamada.get();
		} catch (RestClientResponseException e) {
			throw traducir(e);
		} catch (ResourceAccessException e) {
			throw sinConexion();
		}
	}

	private static MercadoPagoException traducir(RestClientResponseException e) {
		return switch (e.getStatusCode().value()) {
			case 401, 403 -> new MercadoPagoException(
					"Mercado Pago no acepta la clave (Access Token). Revisala en Carta y mesas → Point.");
			case 404 -> new MercadoPagoException("Mercado Pago no encuentra ese Point o ese cobro.");
			case 409 -> new MercadoPagoException("El Point está ocupado con otro cobro. Terminalo o cancelalo en el Point.");
			default -> new MercadoPagoException("Mercado Pago respondió con un error (" + e.getStatusCode().value()
					+ "). Probá de nuevo o cobrá a mano.");
		};
	}

	private static MercadoPagoException sinConexion() {
		return new MercadoPagoException("No hay conexión con Mercado Pago. Revisá internet o cobrá a mano en el Point.");
	}
}
