package ar.edu.utn.frba.ddsi.logisticas.models.repositories;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RepositorioItemEntrega extends MongoRepository<ItemEntrega, UUID> {
    List<ItemEntrega> findByEstado(EstadoEntrega estado);
    Page<ItemEntrega> findByEstado(EstadoEntrega estado, Pageable pageable);
}