package ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox.PublicacionPendiente;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a la outbox durable de publicaciones a RabbitMQ. */
public interface RepositorioDePublicacionesPendientes
    extends JpaRepository<PublicacionPendiente, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PublicacionPendiente p "
        + "WHERE p.proximoIntento <= :ahora "
        + "AND (p.leaseHasta IS NULL OR p.leaseHasta <= :ahora) "
        + "ORDER BY p.fechaCreacion, p.id")
    List<PublicacionPendiente> buscarDisponibles(@Param("ahora") LocalDateTime ahora,
                                                 Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PublicacionPendiente p "
        + "WHERE p.id = :id "
        + "AND p.proximoIntento <= :ahora "
        + "AND (p.leaseHasta IS NULL OR p.leaseHasta <= :ahora)")
    Optional<PublicacionPendiente> buscarPorIdDisponible(@Param("id") UUID id,
                                                         @Param("ahora") LocalDateTime ahora);
}
