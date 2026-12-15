package ar.edu.utn.frba.ddsi.logisticas.models.repositories;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.chofer.Chofer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface RepositorioChoferes extends MongoRepository<Chofer, UUID> {

    @Query("{ 'activo': { $ne: false } }")
    Page<Chofer> findActivos(Pageable pageable);

    @Query("{ 'activo': { $ne: false }, 'disponible': ?0 }")
    Page<Chofer> findActivosByDisponible(boolean disponible, Pageable pageable);

    @Query("{ 'activo': { $ne: false }, $or: [ { 'nombre': { '$regex': ?0, '$options': 'i' } }, { 'email': { '$regex': ?0, '$options': 'i' } } ] }")
    Page<Chofer> findActivosByTexto(String regex, Pageable pageable);

    @Query("{ 'activo': { $ne: false }, 'disponible': ?1, $or: [ { 'nombre': { '$regex': ?0, '$options': 'i' } }, { 'email': { '$regex': ?0, '$options': 'i' } } ] }")
    Page<Chofer> findActivosByTextoYDisponible(String regex, boolean disponible, Pageable pageable);
}