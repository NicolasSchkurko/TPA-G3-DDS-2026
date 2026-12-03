package ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.Bienes.SubcategoriaBien;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio JPA de SubcategoriaBien, expuesto a través de la fachada de repositorios.
 * Las búsquedas exactas son para el alta; las laxa (IgnoreCase) para resolver bienes.
 */
public interface RepositorioDeSubcategoriasDeBienes extends JpaRepository<SubcategoriaBien, UUID> {
    Optional<SubcategoriaBien> findByNombreAndCategoriaNombre(String nombre, String categoriaNombre);

    Optional<SubcategoriaBien> findByNombreIgnoreCaseAndCategoriaNombreIgnoreCase(String nombre,
                                                                                  String categoriaNombre);

    /** Lista porque el mismo nombre de subcategoría puede estar colgado de varias categorías. */
    List<SubcategoriaBien> findByNombreIgnoreCase(String nombre);

    default SubcategoriaBien guardar(SubcategoriaBien subcategoria) { return save(subcategoria); }

    default Optional<SubcategoriaBien> buscarPorNombreYCategoria(String nombre, String nombreCategoria) {
        return findByNombreAndCategoriaNombre(nombre, nombreCategoria);
    }

    default Optional<SubcategoriaBien> buscarPorNombreYCategoriaIgnorandoCase(String nombre,
                                                                              String nombreCategoria) {
        return findByNombreIgnoreCaseAndCategoriaNombreIgnoreCase(nombre, nombreCategoria);
    }

    default List<SubcategoriaBien> buscarPorNombreIgnorandoCase(String nombre) {
        return findByNombreIgnoreCase(nombre);
    }

}
