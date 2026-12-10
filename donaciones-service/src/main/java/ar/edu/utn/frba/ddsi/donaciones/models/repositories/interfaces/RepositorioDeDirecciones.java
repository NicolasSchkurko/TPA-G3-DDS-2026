package ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.direccion.Direccion;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioDeDirecciones extends JpaRepository<Direccion, UUID> {

    /** Direcciones que el cron de geocoding todavía puede reintentar. */
    @Query("""
            select d from Direccion d
            where (d.latitud is null or d.longitud is null)
              and d.calleUno is not null
              and d.calleUno <> ''
              and d.intentosGeocoding < :intentosMaximos
              and (d.ultimoIntentoGeocoding is null or d.ultimoIntentoGeocoding < :limite)
            order by d.id
            """)
    List<Direccion> buscarPendientesGeocoding(
            @Param("limite") LocalDateTime limite,
            @Param("intentosMaximos") int intentosMaximos,
            Pageable pageable);

    /** Direcciones de entidades beneficiarias pendientes. Son domicilios públicos: los únicos que
     * pueden enviarse al respaldo de Nominatim. */
    @Query("""
            select d from Direccion d
            where (d.latitud is null or d.longitud is null)
              and d.calleUno is not null
              and d.calleUno <> ''
              and d.intentosGeocoding < :intentosMaximos
              and (d.ultimoIntentoGeocoding is null or d.ultimoIntentoGeocoding < :limite)
              and exists (select e.id from EntidadBeneficiaria e where e.direccion = d)
            order by d.id
            """)
    List<Direccion> buscarPendientesGeocodingDeEntidades(
            @Param("limite") LocalDateTime limite,
            @Param("intentosMaximos") int intentosMaximos,
            Pageable pageable);

    /** Relee las direcciones con lock de escritura antes de aplicar resultados de Georef. Evita pisar
     * coordenadas que otra instancia haya guardado mientras esta esperaba la respuesta HTTP. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Direccion d where d.id in :ids")
    List<Direccion> buscarParaActualizar(@Param("ids") Collection<UUID> ids);
}
