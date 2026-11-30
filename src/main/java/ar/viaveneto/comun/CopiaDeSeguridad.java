package ar.viaveneto.comun;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cuando el sistema corre en la PC del local, guarda una copia de la base por día
 * (viaveneto-AAAA-MM-DD.zip) y borra las que tienen más de {@code viaveneto.copias.dias}.
 * Solo se activa si está configurada {@code viaveneto.copias.carpeta}.
 */
@Component
@ConditionalOnProperty("viaveneto.copias.carpeta")
public class CopiaDeSeguridad {

	private static final Logger log = LoggerFactory.getLogger(CopiaDeSeguridad.class);
	private static final String PREFIJO = "viaveneto-";
	private static final String EXTENSION = ".zip";

	private final JdbcTemplate jdbc;
	private final Clock reloj;
	private final Path carpeta;
	private final int diasQueSeGuardan;

	public CopiaDeSeguridad(JdbcTemplate jdbc, Clock reloj,
			@Value("${viaveneto.copias.carpeta}") String carpeta,
			@Value("${viaveneto.copias.dias:30}") int diasQueSeGuardan) {
		this.jdbc = jdbc;
		this.reloj = reloj;
		this.carpeta = Path.of(carpeta).toAbsolutePath();
		this.diasQueSeGuardan = diasQueSeGuardan;
	}

	/** Si la PC estuvo apagada a la hora de la copia, la hace al volver a arrancar. */
	@EventListener(ApplicationReadyEvent.class)
	public void alArrancar() {
		if (!Files.exists(archivoDe(hoy()))) {
			copiarSinFallar();
		}
	}

	@Scheduled(cron = "${viaveneto.copias.cron:0 0 4 * * *}", zone = "America/Argentina/Buenos_Aires")
	public void todosLosDias() {
		copiarSinFallar();
	}

	public synchronized Path copiar() throws IOException {
		Files.createDirectories(carpeta);
		Path destino = archivoDe(hoy());
		Path temporal = carpeta.resolve(destino.getFileName() + ".tmp");
		Files.deleteIfExists(temporal);
		// SCRIPT guarda todo como SQL comprimido; se restaura con RUNSCRIPT FROM '...' COMPRESSION ZIP
		jdbc.execute("SCRIPT TO '" + temporal.toString().replace("'", "''") + "' COMPRESSION ZIP");
		Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
		borrarViejas();
		log.info("Copia de seguridad guardada en {}", destino);
		return destino;
	}

	private void copiarSinFallar() {
		try {
			copiar();
		} catch (Exception e) {
			log.error("No se pudo guardar la copia de seguridad en {}", carpeta, e);
		}
	}

	private void borrarViejas() throws IOException {
		LocalDate limite = hoy().minusDays(diasQueSeGuardan);
		List<Path> copias;
		try (Stream<Path> archivos = Files.list(carpeta)) {
			copias = archivos.filter(p -> fechaDe(p) != null && fechaDe(p).isBefore(limite)).toList();
		}
		for (Path vieja : copias) {
			Files.deleteIfExists(vieja);
		}
	}

	private Path archivoDe(LocalDate fecha) {
		return carpeta.resolve(PREFIJO + fecha + EXTENSION);
	}

	private static LocalDate fechaDe(Path archivo) {
		String nombre = archivo.getFileName().toString();
		if (!nombre.startsWith(PREFIJO) || !nombre.endsWith(EXTENSION)) {
			return null;
		}
		try {
			return LocalDate.parse(nombre.substring(PREFIJO.length(), nombre.length() - EXTENSION.length()));
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	private LocalDate hoy() {
		return LocalDate.now(reloj);
	}
}
