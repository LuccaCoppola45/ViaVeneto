package ar.viaveneto.comun;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = { "viaveneto.copias.carpeta=target/copias-test", "viaveneto.copias.dias=30" })
class CopiaDeSeguridadTest {

	private static final Path CARPETA = Path.of("target/copias-test");

	@Autowired CopiaDeSeguridad copias;

	@Test
	void alArrancarYaQuedaLaCopiaDeHoyConLosDatos() throws IOException {
		Path hoy = CARPETA.resolve("viaveneto-" + LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires")) + ".zip");
		assertThat(hoy).exists();
		try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(hoy))) {
			assertThat(zip.getNextEntry()).isNotNull();
			assertThat(new String(zip.readAllBytes())).containsIgnoringCase("insert into");
		}
	}

	@Test
	void borraLasCopiasDeHaceMasDeUnMesYDejaElResto() throws IOException {
		Files.createDirectories(CARPETA);
		Path vieja = Files.writeString(CARPETA.resolve("viaveneto-2000-01-01.zip"), "x");
		Path reciente = Files.writeString(CARPETA.resolve("viaveneto-" + LocalDate.now().minusDays(3) + ".zip"), "x");
		Path otra = Files.writeString(CARPETA.resolve("anotaciones.txt"), "x");

		copias.copiar();

		assertThat(vieja).doesNotExist();
		assertThat(reciente).exists();
		assertThat(otra).exists();
	}

	@AfterAll
	static void limpiar() throws IOException {
		if (Files.exists(CARPETA)) {
			try (Stream<Path> todo = Files.walk(CARPETA)) {
				todo.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
			}
		}
	}
}
