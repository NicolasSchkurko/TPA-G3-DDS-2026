package ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.algoritmosdeasignacion.AlgoritmoAsignacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.algoritmosdeasignacion.CompatibilidadSemantica;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.algoritmosdeasignacion.SubAtendidos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.entidadbeneficiaria.EntidadBeneficiaria;

import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorAsignaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeResultadosMatchmaking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Asignador de donaciones.
 *
 * Procesa donaciones mediante múltiples algoritmos, calcula intersecciones de propuestas
 * y asigna scores basándose en la suma de posiciones.
 */

public class AsignadorDonaciones {

    // Logger en vez de System.out/System.err: el matchmaking corre desde un scheduler, así que
    // su salida es la única traza de qué pasó. Por stdout crudo no queda ni el nivel ni el
    // timestamp ni la clase, y no es consultable desde Loki como el resto de los servicios.
    private static final Logger log = LoggerFactory.getLogger(AsignadorDonaciones.class);

    private final List<AlgoritmoAsignacion> algoritmos;
    private final Map<UUID, Integer> cantidadesVigentesPorNecesidad;
    private final RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking;
    private GestorMatchmaking gestorMatchmaking;
    private GestorAsignaciones gestorAsignaciones;

    public AsignadorDonaciones(GestorMatchmaking gestorMatchmaking, GestorAsignaciones gestorAsignaciones, RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking) {
        this(gestorMatchmaking, gestorAsignaciones, repositorioDeResultadosMatchmaking, null, null);
    }

    public AsignadorDonaciones(GestorMatchmaking gestorMatchmaking, GestorAsignaciones gestorAsignaciones, RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking, Map<UUID, Integer> donacionesUltimoTrimestrePorEntidad) {
        this(gestorMatchmaking, gestorAsignaciones, repositorioDeResultadosMatchmaking,
            donacionesUltimoTrimestrePorEntidad, null);
    }

    public AsignadorDonaciones(GestorMatchmaking gestorMatchmaking, GestorAsignaciones gestorAsignaciones, RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking, Map<UUID, Integer> donacionesUltimoTrimestrePorEntidad, Map<UUID, Integer> cantidadesVigentesPorNecesidad) {
        this(gestorMatchmaking, gestorAsignaciones, repositorioDeResultadosMatchmaking,
            donacionesUltimoTrimestrePorEntidad, cantidadesVigentesPorNecesidad, null);
    }

    /**
     * Variante con algoritmos elegidos por configuracion (admin). Con {@code null} corren
     * ambos algoritmos, como históricamente.
     */
    public AsignadorDonaciones(GestorMatchmaking gestorMatchmaking, GestorAsignaciones gestorAsignaciones, RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking, Map<UUID, Integer> donacionesUltimoTrimestrePorEntidad, Map<UUID, Integer> cantidadesVigentesPorNecesidad, List<AlgoritmoAsignacion> algoritmosElegidos) {
        this.repositorioDeResultadosMatchmaking = repositorioDeResultadosMatchmaking;
        this.algoritmos = new ArrayList<>();
        this.gestorMatchmaking = gestorMatchmaking;
        this.gestorAsignaciones = gestorAsignaciones;
        this.cantidadesVigentesPorNecesidad = cantidadesVigentesPorNecesidad;
        if (algoritmosElegidos == null) {
            algoritmos.add(new CompatibilidadSemantica());
            algoritmos.add(new SubAtendidos(donacionesUltimoTrimestrePorEntidad));
        } else {
            algoritmos.addAll(algoritmosElegidos);
        }
    }

    public List<AlgoritmoAsignacion> getAlgoritmos() {
        return Collections.unmodifiableList(algoritmos);
    }

    public void ejecutarMatchmakingBatch(List<Donacion> todasLasDonaciones, List<EntidadBeneficiaria> todasLasEntidades) {
        if (todasLasDonaciones == null || todasLasEntidades == null) {
            return;
        }

        for (Donacion donacion : todasLasDonaciones) {
            try {
                procesarMatchmaking(donacion, todasLasEntidades);
            } catch (Exception e) {
                // El stack trace importa: la excepción se traga acá para que una donación fallada
                // no corte el lote, así que este log es el único rastro que queda.
                log.error("Error al procesar matchmaking para la donación {}: {}", donacion.getId(), e.getMessage(), e);
            }
        }
    }

    /**
     * Procesa una donación:
     * 1. Ejecuta algoritmos y obtiene una lista plana de propuestas.
     * 2. Calcula la intersección y la devuelve ya consolidada y enriquecida.
     * 3. Si NO hay intersección, devuelve las propuestas originales intactas.
     */
    public void procesarMatchmaking(Donacion donacion, List<EntidadBeneficiaria> todasLasEntidades) {
        if (donacion != null && donacion.getId() != null) {
            // Un rerun debe limpiar también duplicados históricos. La consulta singular fallaba
            // cuando una donación ya tenía más de un resultado de matchmaking.
            repositorioDeResultadosMatchmaking.eliminarResultadosPorDonacionId(donacion.getId());
        }

        validarAlgoritmosConfigurados();

        // Excluir la entidad propia del donante ANTES de ejecutar los algoritmos, para que
        // no aparezca en ningún ranking ni en la intersección.
        List<EntidadBeneficiaria> entidadesElegibles = todasLasEntidades;
        if (entidadesElegibles != null) {
            entidadesElegibles = entidadesElegibles.stream()
                    .filter(e -> !EntidadPropia.esPropia(donacion == null ? null : donacion.getDonante(), e))
                    .collect(Collectors.toList());
        }

        // 1. Ejecutar todos los algoritmos devolviendo una única lista plana
        List<PropuestaAsignacion> todasLasPropuestas = ejecutarTodosLosAlgoritmos(donacion, entidadesElegibles);

        // 2. Calcular la intersección consolidada
        List<PropuestaAsignacion> interseccion = obtenerInterseccion(todasLasPropuestas);
        boolean huboCoincidenciaTotal = !interseccion.isEmpty();

        List<PropuestaAsignacion> resultadoFinal;

        // 3. Procesar según la existencia de intersección
        if (huboCoincidenciaTotal) {
            resultadoFinal = interseccion;
        } else {
            // Si no hay intersección, ordenar por posición original y devolverlas nativas
            todasLasPropuestas.sort(Comparator.comparingInt(PropuestaAsignacion::getPosicion));
            for (int i = 0; i < todasLasPropuestas.size(); i++) {
                todasLasPropuestas.get(i).setPosicion(i + 1);
            }
            resultadoFinal = todasLasPropuestas;
        }

        // 4. Si ninguna entidad tiene una necesidad compatible, no hay nada para aprobar:
        // la donación se queda en su estado actual (EN_DEPOSITO) en lugar de pasar a
        // PENDIENTE_ASIGNACION con un ResultadoMatchmaking sin propuestas.
        if (resultadoFinal == null || resultadoFinal.isEmpty()) {
            log.info("Sin propuestas para la donación {}: se mantiene en EN_DEPOSITO.", donacion.getId());
            return;
        }

        // 5. Procesar resultado final
        registrarDonacionPendienteDeAprobacion(donacion, resultadoFinal, huboCoincidenciaTotal);
    }


    // --------------------------------------------------
    // Métodos privados
    // --------------------------------------------------

    private void validarAlgoritmosConfigurados() {
        if (algoritmos.isEmpty()) {
            throw new IllegalStateException("No hay algoritmos configurados.");
        }
    }

    /**
     * Ejecuta todos los algoritmos y recolecta todo en una sola lista.
     */
    private List<PropuestaAsignacion> ejecutarTodosLosAlgoritmos(
            Donacion donacion,
            List<EntidadBeneficiaria> todasLasEntidades) {

        List<PropuestaAsignacion> listaPlana = new ArrayList<>();
        for (AlgoritmoAsignacion algoritmo : this.algoritmos) {
            listaPlana.addAll(algoritmo.rankear(donacion, todasLasEntidades, cantidadesVigentesPorNecesidad));
        }
        return listaPlana;
    }

    /**
     * Agrupa, filtra la intersección y consolida los datos en una sola lista final.
     * Todo el uso de Maps queda contenido y aislado aquí dentro.
     */
    private List<PropuestaAsignacion> obtenerInterseccion(List<PropuestaAsignacion> todasLasPropuestas) {
        int totalAlgoritmos = this.algoritmos.size();

        List<PropuestaAsignacion> interseccionEnriquecida = todasLasPropuestas.stream()
                .collect(Collectors.groupingBy(p -> p.getNecesidad().getId())) // Agrupa por UUID
                .values().stream()
                .filter(apariciones -> apariciones.size() == totalAlgoritmos) // Filtra las que están en todos
                .map(this::consolidarApariciones) // Convierte cada grupo en 1 propuesta consolidada
                .sorted(Comparator.comparingDouble(PropuestaAsignacion::getScore)) // Ordena por score
                .collect(Collectors.toList());

        // Asignamos el índice final
        for (int i = 0; i < interseccionEnriquecida.size(); i++) {
            interseccionEnriquecida.get(i).setPosicion(i + 1);
        }

        return interseccionEnriquecida;
    }

    /**
     * Toma las apariciones de una misma necesidad en distintos algoritmos y las fusiona.
     */
    private PropuestaAsignacion consolidarApariciones(List<PropuestaAsignacion> apariciones) {
        PropuestaAsignacion representativa = apariciones.get(0);

        // En la intersección, el score es simplemente la suma de posiciones
        double scoreNumerico = apariciones.stream().mapToInt(PropuestaAsignacion::getPosicion).sum();

        return new PropuestaAsignacion(
                representativa.getEntidad(),
                representativa.getNecesidad(),
                "Interseccion",
                0, // Posición final a determinar después de ordenar
                scoreNumerico
        );
    }


    //cambie que el gestor se encargue de cambiar el estado y que el repo guarde los resultados
    private void registrarDonacionPendienteDeAprobacion(
            Donacion donacion,
            List<PropuestaAsignacion> resultadoFinal,
            boolean huboCoincidenciaTotal) {
        // A debug: volcar todas las propuestas en cada donación llenaba el log del scheduler.
        // Con el {} de slf4j el toString de la lista recién se arma si debug está habilitado;
        // la concatenación anterior lo construía siempre, incluso sin nadie leyéndolo.
        log.debug("Propuestas para la donación {}: {}", donacion.getId(), resultadoFinal);

        // Guardar el resultado PRIMERO: si ya existe uno para esta donación (guardar() tira
        // IllegalArgumentException), el estado no debe cambiar a PENDIENTE_ASIGNACION. Con el
        // orden inverso, una donación podía quedar en PENDIENTE_ASIGNACION sin
        // ResultadoMatchmaking y, como buscarIdsSinAsignar() sólo trae EN_DEPOSITO, el
        // scheduler nunca la volvía a recoger.
        ResultadoMatchmaking resultado = new ResultadoMatchmaking(
                donacion,
                resultadoFinal,
                huboCoincidenciaTotal
        );

        repositorioDeResultadosMatchmaking.guardar(resultado);

        gestorAsignaciones.cambiarEstado(donacion.getId(), "PENDIENTE_ASIGNACION", "Añadida a un resultadoMatchmaking");
    }
}
