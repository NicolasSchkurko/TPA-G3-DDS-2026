package ar.edu.utn.frba.ddsi.logisticas.models.repositories;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.configuracion.Configuracion;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RepositorioConfiguracion extends MongoRepository<Configuracion, String> {
}
