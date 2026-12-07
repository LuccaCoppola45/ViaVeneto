package ar.viaveneto.caja;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GastoRepository extends JpaRepository<Gasto, Long> {

	@Query("select g from Gasto g where g.turno.id in :turnos order by g.fecha")
	List<Gasto> findByTurnos(Collection<Long> turnos);

	@Query("select g from Gasto g where g.fecha >= :desde and g.fecha < :hasta order by g.fecha")
	List<Gasto> findEntre(LocalDateTime desde, LocalDateTime hasta);
}
