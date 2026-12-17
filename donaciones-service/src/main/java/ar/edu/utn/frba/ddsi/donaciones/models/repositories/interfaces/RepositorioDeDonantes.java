package ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.formulario.Formulario;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.Mail;
import java.util.Optional;

/** Repositorio Spring Data JPA para Donante. */
public interface RepositorioDeDonantes extends JpaRepository<Donante, UUID> {

  @Query("SELECT d FROM Donante d WHERE d.activo = true AND ("
      + " (TYPE(d.persona) = Humana AND ("
      + "   LOWER(TREAT(d.persona AS Humana).nombre) = LOWER(:nombre) OR "
      + "   LOWER(TREAT(d.persona AS Humana).apellido) = LOWER(:nombre) OR "
      + "   LOWER(CONCAT(TREAT(d.persona AS Humana).nombre, ' ', TREAT(d.persona AS Humana).apellido)) = LOWER(:nombre)"
      + " )) OR "
      + " (TYPE(d.persona) = Juridica AND LOWER(TREAT(d.persona AS Juridica).razonSocial) = LOWER(:nombre))"
      + ")")
  List<Donante> buscarPorNombreActivo(@Param("nombre") String nombre);

  @Query(value = """
      SELECT d FROM Donante d
      LEFT JOIN d.persona p
      WHERE d.activo = true
        AND (:q IS NULL OR
          LOWER(COALESCE(TREAT(p AS Humana).nombre, '')) LIKE :q OR
          LOWER(COALESCE(TREAT(p AS Humana).apellido, '')) LIKE :q OR
          LOWER(COALESCE(TREAT(p AS Juridica).razonSocial, '')) LIKE :q OR
          LOWER(COALESCE(TREAT(p AS Juridica).cuit, '')) LIKE :q)
        AND (:tipo IS NULL OR
          (:tipo = 'HUMANA' AND TYPE(p) = Humana) OR
          (:tipo = 'JURIDICA' AND TYPE(p) = Juridica))
      """, countQuery = """
      SELECT COUNT(d) FROM Donante d
      LEFT JOIN d.persona p
      WHERE d.activo = true
        AND (:q IS NULL OR
          LOWER(COALESCE(TREAT(p AS Humana).nombre, '')) LIKE :q OR
          LOWER(COALESCE(TREAT(p AS Humana).apellido, '')) LIKE :q OR
          LOWER(COALESCE(TREAT(p AS Juridica).razonSocial, '')) LIKE :q OR
          LOWER(COALESCE(TREAT(p AS Juridica).cuit, '')) LIKE :q)
        AND (:tipo IS NULL OR
          (:tipo = 'HUMANA' AND TYPE(p) = Humana) OR
          (:tipo = 'JURIDICA' AND TYPE(p) = Juridica))
      """)
  Page<Donante> buscarAdmin(@Param("q") String q, @Param("tipo") String tipo, Pageable pageable);

  Page<Donante> findByActivoTrue(Pageable pageable);

  /** Donante activo vinculado a la cuenta de Keycloak indicada. */
  Optional<Donante> findByKeycloakSubAndActivoTrue(String keycloakSub);

  @Query("""
      SELECT DISTINCT d FROM Donante d
      JOIN d.persona p
      JOIN p.mediosDeContacto mc
      JOIN mc.listaMediosDeContacto m
      WHERE TYPE(m) = Mail
        AND LOWER(TREAT(m AS Mail).direccionMail) = LOWER(:email)
        AND d.activo = true
      """)
  List<Donante> buscarPorEmailContactoList(@Param("email") String email);


  /** Donantes activos cuya última donación es anterior a limite y que no recibieron el aviso de inactividad
   * desde esa última donación. */
  @Query("""
      SELECT d FROM Donante d
      WHERE d.activo = true
        AND (SELECT MAX(f.fechaRealizacion) FROM Formulario f WHERE f.donante = d) < :limite
        AND (d.ultimaNotificacionInactividad IS NULL
             OR d.ultimaNotificacionInactividad < (SELECT MAX(f2.fechaRealizacion) FROM Formulario f2 WHERE f2.donante = d))
      ORDER BY d.id
      """)
  List<Donante> buscarInactivosParaNotificar(@Param("limite") LocalDate limite,
                                             Pageable pageable);

    default void guardar(Donante donante) {
        if (donante != null && donante.getId() != null) {
            if (existsById(donante.getId())) {
                throw new IllegalArgumentException("Ya existe un donante con el ID: " + donante.getId());
            }
            save(donante);
        }
    }

    default List<Donante> obtenerTodos() { return findAll(); }

    default Page<Donante> obtenerTodosActivos(Pageable pageable) { return findByActivoTrue(pageable); }

    default Optional<Donante> buscarPorId(UUID id) { return findById(id); }

    /** Donante activo vinculado a la cuenta de Keycloak indicada. */
    default Optional<Donante> buscarPorKeycloakSub(String keycloakSub) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            return Optional.empty();
        }
        return findByKeycloakSubAndActivoTrue(keycloakSub.trim());
    }

    /** Donante activo cuyo persona tiene ese mail como medio de contacto (el primero si hay duplicados). */
    default Optional<Donante> buscarPorEmailContacto(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        List<Donante> resultados = buscarPorEmailContactoList(email.trim().toLowerCase());
        return resultados.isEmpty() ? Optional.empty() : Optional.of(resultados.get(0));
    }

    default Optional<Donante> buscarPorNombre(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return Optional.empty();
        }
        List<Donante> resultados = buscarPorNombreActivo(nombre.trim());
        return resultados.isEmpty() ? Optional.empty() : Optional.of(resultados.get(0));
    }

    default void actualizar(UUID idOriginal, Donante donanteActualizado) {
        if (existsById(idOriginal)) {
            save(donanteActualizado);
        } else {
            throw new IllegalArgumentException("No se encontró el donante a actualizar.");
        }
    }

    default void eliminarPorId(UUID id) { deleteById(id); }

    default Donante modificarDonante(UUID idOriginal, Donante datosNuevos) {
        Donante existente = findById(idOriginal)
            .orElseThrow(() -> new IllegalArgumentException("No se encontró el donante con ID: " + idOriginal));
        existente.setDireccion(datosNuevos.getDireccion());
        save(existente);
        return existente;
    }

    default void agregarFormularioADonante(UUID idDonante, Formulario nuevoFormulario) {
        findById(idDonante).ifPresent(donante -> {
            donante.agregarFormulario(nuevoFormulario);
            save(donante);
        });
    }

}
