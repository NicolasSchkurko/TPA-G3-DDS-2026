package ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.configuracion.Configuracion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface  RepositorioConfiguracion extends JpaRepository<Configuracion, String> {
}
