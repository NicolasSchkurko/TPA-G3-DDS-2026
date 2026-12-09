package ar.edu.utn.frba.ddsi.incentivos.services;

import ar.edu.utn.frba.ddsi.incentivos.dto.Perfil.DonacionDestacadaDTO;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.Actividad.ImpactoDonacion;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.SpringRepositories.RepositorioDonaciones;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.EstrategiaDestacadas;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.FabricaEstrategiasDestacadas;
import ar.edu.utn.frba.ddsi.incentivos.services.configuracion.ConfiguracionService;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Donaciones entregadas que se publican en el landing público, según la estrategia pedida. */
@Service
public class DestacadasService {

    /** Tope del parámetro {@code limite} para no cargar la tabla completa. */
    public static final int LIMITE_MAXIMO = 100;

    private final RepositorioDonaciones repositorio;
    private final FabricaEstrategiasDestacadas fabrica;
    private final String estrategiaPredeterminada;
    private final int limitePredeterminado;
    private final ConfiguracionService configuracion;

    public DestacadasService(
            RepositorioDonaciones repositorio,
            FabricaEstrategiasDestacadas fabrica,
            ConfiguracionService configuracion,
            @Value("${incentivos.destacadas.estrategia:mision}") String estrategiaPredeterminada,
            @Value("${incentivos.destacadas.limite:30}") int limitePredeterminado) {
        this.repositorio = repositorio;
        this.fabrica = fabrica;
        this.configuracion = configuracion;
        this.estrategiaPredeterminada = estrategiaPredeterminada;
        this.limitePredeterminado = limitePredeterminado;
    }

    /**
     * Devuelve las donaciones destacadas según la estrategia y el límite pedidos.
     *
     * @param limite      cantidad solicitada; {@code null} usa el valor configurado
     * @param estrategia  criterio de selección; {@code null} o vacío usa el configurado
     * @return lista vacía si no hay donaciones que cumplan el criterio
     */
    @Transactional(readOnly = true)
    public List<DonacionDestacadaDTO> obtenerDestacadas(Integer limite, String estrategia) {
        int efectivo = limite == null
                ? configuracion.entero(ConfiguracionService.DESTACADAS_LIMITE, limitePredeterminado)
                : limite;

        if (efectivo < 1 || efectivo > LIMITE_MAXIMO) {
            throw new IllegalArgumentException(
                    "El límite debe estar entre 1 y " + LIMITE_MAXIMO);
        }

        String elegida = estrategia == null || estrategia.isBlank()
                ? configuracion.obtener(ConfiguracionService.DESTACADAS_ESTRATEGIA, estrategiaPredeterminada)
                : estrategia;
        String nombre = elegida.trim().toLowerCase(Locale.ROOT);

        EstrategiaDestacadas criterio = fabrica.obtener(nombre);
        Pageable pagina = PageRequest.of(0, efectivo, criterio.orden());

        return repositorio.findAll(criterio.filtro(), pagina).getContent().stream()
                .map(this::aDTO)
                .toList();
    }

    private DonacionDestacadaDTO aDTO(ImpactoDonacion donacion) {
        return new DonacionDestacadaDTO(
                donacion.getIdDonacion(),
                donacion.getFechaEntrega(),
                donacion.getCantidadBienes(),
                donacion.getCategoria(),
                donacion.getSubCategoria(),
                donacion.getEntidadBeneficiaria());
    }
}
