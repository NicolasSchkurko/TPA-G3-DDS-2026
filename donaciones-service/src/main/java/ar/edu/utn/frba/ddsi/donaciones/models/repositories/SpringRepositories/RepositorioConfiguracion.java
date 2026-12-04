package ar.edu.utn.frba.ddsi.donaciones.models.repositories.SpringRepositories;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.Configuracion.Configuracion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioConfiguracion extends JpaRepository<Configuracion, String> {
}
