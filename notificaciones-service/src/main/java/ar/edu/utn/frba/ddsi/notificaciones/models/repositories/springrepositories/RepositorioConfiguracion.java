package ar.edu.utn.frba.ddsi.notificaciones.models.repositories.springrepositories;

import ar.edu.utn.frba.ddsi.notificaciones.models.entities.configuracion.Configuracion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioConfiguracion extends JpaRepository<Configuracion, String> {
}
