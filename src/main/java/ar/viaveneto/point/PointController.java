package ar.viaveneto.point;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ar.viaveneto.acceso.UsuarioActual;
import ar.viaveneto.point.MercadoPago.Terminal;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PointController {

	private final PointService pointService;

	@GetMapping("/api/point")
	public PointDtos.Estado estado() {
		return pointService.estado();
	}

	@PutMapping("/api/point/clave")
	public List<Terminal> conectar(@RequestBody PointDtos.Clave form) {
		return pointService.conectar(form.accessToken());
	}

	@GetMapping("/api/point/terminales")
	public List<Terminal> terminales() {
		return pointService.terminales();
	}

	@PutMapping("/api/point/terminal")
	public PointDtos.Estado elegirTerminal(@RequestBody PointDtos.ElegirTerminal form) {
		return pointService.elegirTerminal(form.terminalId());
	}

	@DeleteMapping("/api/point")
	public ResponseEntity<Void> desconectar() {
		pointService.desconectar();
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/pedidos/{id}/point")
	public PointDtos.Cobro cobrar(@PathVariable Long id, @RequestBody PointDtos.NuevoCobro form,
			@RequestAttribute(UsuarioActual.ATRIBUTO) UsuarioActual usuario) {
		return pointService.iniciar(id, form.monto(), form.propina(), usuario.nombre());
	}

	@GetMapping("/api/pedidos/{id}/point")
	public ResponseEntity<PointDtos.Cobro> enCurso(@PathVariable Long id) {
		// 204 si no hay ninguno: no es un error, simplemente no hay nada esperando
		return pointService.enCurso(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

	@GetMapping("/api/point/cobros/{id}")
	public PointDtos.Cobro consultar(@PathVariable Long id) {
		return pointService.consultar(id);
	}

	@PostMapping("/api/point/cobros/{id}/cancelar")
	public PointDtos.Cobro cancelar(@PathVariable Long id) {
		return pointService.cancelar(id);
	}
}
