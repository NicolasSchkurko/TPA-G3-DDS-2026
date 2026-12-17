package ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.entidadbeneficiaria.EntidadBeneficiaria;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.necesidades.Necesidad;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.Mail;
import java.util.Optional;

/** Repositorio Spring Data JPA para EntidadBeneficiaria. */
public interface RepositorioDeEntidadesBeneficiarias extends JpaRepository<EntidadBeneficiaria, UUID> {
    @Query(value = """
        SELECT e FROM EntidadBeneficiaria e
        LEFT JOIN e.personaJuridica pj
        WHERE e.activa = true
          AND (:q IS NULL OR
            LOWER(COALESCE(pj.razonSocial, '')) LIKE :q OR
            LOWER(COALESCE(pj.cuit, '')) LIKE :q OR
            LOWER(COALESCE(pj.rubro, '')) LIKE :q)
          AND (:conNecesidades IS NULL OR
            (:conNecesidades = true AND EXISTS (SELECT n FROM e.necesidades n WHERE n.activa = true)) OR
            (:conNecesidades = false AND NOT EXISTS (SELECT n FROM e.necesidades n WHERE n.activa = true)))
        """, countQuery = """
        SELECT COUNT(e) FROM EntidadBeneficiaria e
        LEFT JOIN e.personaJuridica pj
        WHERE e.activa = true
          AND (:q IS NULL OR
            LOWER(COALESCE(pj.razonSocial, '')) LIKE :q OR
            LOWER(COALESCE(pj.cuit, '')) LIKE :q OR
            LOWER(COALESCE(pj.rubro, '')) LIKE :q)
          AND (:conNecesidades IS NULL OR
            (:conNecesidades = true AND EXISTS (SELECT n FROM e.necesidades n WHERE n.activa = true)) OR
            (:conNecesidades = false AND NOT EXISTS (SELECT n FROM e.necesidades n WHERE n.activa = true)))
        """)
    Page<EntidadBeneficiaria> buscarAdmin(@Param("q") String q,
                                         @Param("conNecesidades") Boolean conNecesidades,
                                         Pageable pageable);

    Page<EntidadBeneficiaria> findByActivaTrue(Pageable pageable);

    /** Entidad activa vinculada a la cuenta de Keycloak indicada. */
    Optional<EntidadBeneficiaria> findByKeycloakSubAndActivaTrue(String keycloakSub);

    @Query("""
        SELECT DISTINCT e FROM EntidadBeneficiaria e
        JOIN e.personaJuridica p
        JOIN p.mediosDeContacto mc
        JOIN mc.listaMediosDeContacto m
        WHERE TYPE(m) = Mail
          AND LOWER(TREAT(m AS Mail).direccionMail) = LOWER(:email)
          AND e.activa = true
        """)
    List<EntidadBeneficiaria> buscarPorEmailContactoList(@Param("email") String email);

    @EntityGraph(attributePaths = {"necesidades", "necesidades.subcategoria"})
    List<EntidadBeneficiaria> findByActivaTrue();

    default void guardar(EntidadBeneficiaria entidad) {
        if (entidad != null && entidad.getId() != null) {
            if (findById(entidad.getId()).isPresent()) {
                throw new IllegalArgumentException("Ya existe una entidad con el ID: " + entidad.getId());
            }
            save(entidad);
        }
    }

    default List<EntidadBeneficiaria> obtenerTodas() { return findAll(); }

    default List<EntidadBeneficiaria> obtenerTodasActivas() { return findByActivaTrue(); }

    default Page<EntidadBeneficiaria> obtenerTodasActivas(Pageable pageable) {
        return findByActivaTrue(pageable);
    }

    default Optional<EntidadBeneficiaria> buscarPorId(UUID id) { return findById(id); }

    /** Entidad activa vinculada a la cuenta de Keycloak indicada. */
    default Optional<EntidadBeneficiaria> buscarPorKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            return Optional.empty();
        }
        return findByKeycloakSubAndActivaTrue(keycloakSub.trim());
    }

    /** Entidad activa cuyo responsable tiene ese mail como medio de contacto (la primera si hay duplicados). */
    default Optional<EntidadBeneficiaria> buscarPorEmailContacto(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        List<EntidadBeneficiaria> resultados = buscarPorEmailContactoList(email.trim().toLowerCase());
        return resultados.isEmpty() ? Optional.empty() : Optional.of(resultados.get(0));
    }

    default void actualizar(UUID idOriginal, EntidadBeneficiaria entidadActualizada) {
        if (existsById(idOriginal)) {
            save(entidadActualizada);
        } else {
            throw new IllegalArgumentException("No se encontró la entidad a actualizar.");
        }
    }

    default void eliminarPorId(UUID id) { deleteById(id); }

    default EntidadBeneficiaria modificarEntidad(UUID idOriginal, EntidadBeneficiaria datosNuevos) {
        EntidadBeneficiaria existente = findById(idOriginal)
            .orElseThrow(() -> new IllegalArgumentException("No se encontró la entidad con ID: " + idOriginal));
        existente.setDireccion(datosNuevos.getDireccion());
        save(existente);
        return existente;
    }

    default void agregarNecesidadAEntidad(UUID idEntidad, Necesidad nuevaNecesidad) {
        EntidadBeneficiaria entidad = findById(idEntidad)
            .orElseThrow(() -> new IllegalArgumentException("No se pudo agregar necesidad: Entidad no encontrada."));
        entidad.agregarNecesidad(nuevaNecesidad);
        save(entidad);
    }

    default void eliminarNecesidadDeEntidad(UUID idEntidad, UUID idNecesidad) {
        EntidadBeneficiaria entidad = findById(idEntidad)
            .orElseThrow(() -> new IllegalArgumentException("No se encontró la entidad con ID: " + idEntidad));
        Necesidad necesidad = entidad.buscarNecesidadPorId(idNecesidad)
            .orElseThrow(() -> new IllegalArgumentException("No se encontró la necesidad con ID: " + idNecesidad));
        entidad.eliminarNecesidad(necesidad);
        save(entidad);
    }

}
