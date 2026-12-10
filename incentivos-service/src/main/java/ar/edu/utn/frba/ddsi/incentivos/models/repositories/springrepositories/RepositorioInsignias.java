package ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.insignia.Insignia;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RepositorioInsignias extends JpaRepository<Insignia, UUID> {
}
