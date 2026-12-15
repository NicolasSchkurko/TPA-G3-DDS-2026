package ar.edu.utn.frba.ddsi.logisticas.models.repositories;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RepositorioRutas extends MongoRepository<Ruta, UUID> {

    Optional<Ruta> findFirstByParadasItemsIdDonacion(UUID idDonacion);

    Optional<Ruta> findFirstByParadasItemsIdDonacionAndEstado(UUID idDonacion, EstadoRuta estado);

    Optional<Ruta> findFirstByCamionAsignadoChoferIdChoferAndEstado(UUID idChofer, EstadoRuta estado);

    List<Ruta> findByEstadoIn(Collection<EstadoRuta> estados);
    /** Ruta del camión que todavía no terminó (programada o en curso). */
    Optional<Ruta> findFirstByCamionAsignadoPatenteAndEstadoIn(String patente, Collection<EstadoRuta> estados);
    /** Ruta del chofer que todavía no terminó (programada o en curso). */
    Optional<Ruta> findFirstByCamionAsignadoChoferIdChoferAndEstadoIn(UUID idChofer, Collection<EstadoRuta> estados);

    Page<Ruta> findByCamionAsignadoChoferIdChofer(UUID idChofer, Pageable pageable);

    @Query("{ 'estado': ?0 }")
    Page<Ruta> buscarPorEstado(EstadoRuta estado, Pageable pageable);

    @Query("{ 'camionAsignado.patente': { '$regex': ?0, '$options': 'i' } }")
    Page<Ruta> buscarPorPatente(String regex, Pageable pageable);

    @Query("{ 'estado': ?0, 'camionAsignado.patente': { '$regex': ?1, '$options': 'i' } }")
    Page<Ruta> buscarPorEstadoYPatente(EstadoRuta estado, String regex, Pageable pageable);
}
