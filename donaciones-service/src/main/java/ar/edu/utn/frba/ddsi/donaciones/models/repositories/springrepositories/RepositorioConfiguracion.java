package ar.edu.utn.frba.ddsi.donaciones.models.repositories.springrepositories;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.configuracion.Configuracion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioConfiguracion extends JpaRepository<Configuracion, String> {
}
