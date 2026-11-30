package ar.viaveneto.point;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface CobroPointRepository extends JpaRepository<CobroPoint, Long> {

	/** Bloquea el cobro mientras se consulta: si dos pantallas preguntan a la vez, el pago se anota una sola vez. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from CobroPoint c where c.id = :id")
	Optional<CobroPoint> findByIdParaActualizar(Long id);

	Optional<CobroPoint> findFirstByEstadoOrderByIdDesc(CobroPoint.Estado estado);

	Optional<CobroPoint> findFirstByPedidoIdAndEstadoOrderByIdDesc(Long pedidoId, CobroPoint.Estado estado);
}
