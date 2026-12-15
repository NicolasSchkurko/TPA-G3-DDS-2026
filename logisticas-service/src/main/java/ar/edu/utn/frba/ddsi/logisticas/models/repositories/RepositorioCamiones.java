package ar.edu.utn.frba.ddsi.logisticas.models.repositories;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RepositorioCamiones extends MongoRepository<Camion, String> {

    Optional<Camion> findByChofer_IdChofer(UUID idChofer);

    Page<Camion> findByPatenteContainingIgnoreCase(String patente, Pageable pageable);

    Page<Camion> findByDisponible(Boolean disponible, Pageable pageable);

    Page<Camion> findByPatenteContainingIgnoreCaseAndDisponible(String patente, Boolean disponible, Pageable pageable);
}