package ar.edu.utn.frba.ddsi.incentivos.models.serviciosinternos;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.categoriaperfil.Categoria;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.factory.MisionFactory;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.Mision;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.operacion.operaciones.CantidadCoincidencias;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories.RepositorioCategorias;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories.RepositorioMisiones;
import com.fasterxml.jackson.databind.node.TextNode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Siembra el programa base de categorías y misiones la primera vez que arranca el servicio, en una base
 * vacía. @Order(1) lo hace correr primero. */
@Component
@Order(1)
public class InicializadorCategorias implements CommandLineRunner {

    private final RepositorioCategorias repositorioCategorias;
    private final RepositorioMisiones repositorioMisiones;
    private final MisionFactory misionFactory;

    public InicializadorCategorias(RepositorioCategorias repositorioCategorias,
                                   RepositorioMisiones repositorioMisiones,
                                   MisionFactory misionFactory) {
        this.repositorioCategorias = repositorioCategorias;
        this.repositorioMisiones = repositorioMisiones;
        this.misionFactory = misionFactory;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (repositorioCategorias.count() != 0) {
            actualizarUrlsDeInsigniasDeEjemplo();
            actualizarReglaDeDonacionesExitosas();
            return;
        }

        // Cada insignia lleva su propio texto e imagen; la imagen es una URL de referencia.
        Mision misionPrimera = misionFactory.crearMision(
            null,
            "Primera donación",
            "Realiza tu primera donación para empezar a colaborar.",
            "Primer paso",
            "Otorgada a quien completa su primera donación al programa.",
            null,
            null,
            misionFactory.crearAtributoImpacto("ESTADO"),
            misionFactory.crearOperacion("COINCIDENCIAS", 1, null, "ENTREGADA")
        );
        Mision misionRacha = misionFactory.crearMision(
            null,
            "Racha",
            "Realiza 1 donación durante 3 meses consecutivos.",
            "Constancia solidaria",
            "Reconoce la continuidad: una donación en cada uno de tres meses seguidos.",
            null,
            misionFactory.crearConstancia(1, "MONTHS"),
            misionFactory.crearAtributoImpacto("ESTADO"),
            misionFactory.crearOperacion("COINCIDENCIAS", 3, null, "ENTREGADA")
        );
        Mision misionCompletitud = misionFactory.crearMision(
            null,
            "Completitud",
            "Realiza 5 donaciones de al menos 3 categorías distintas.",
            "Donador versátil",
            "Se otorga al donante que reparte su ayuda entre varias categorías de bienes.",
            null,
            null,
            misionFactory.crearAtributoImpacto("CATEGORIA"),
            misionFactory.crearOperacion("VALORES_DISTINTOS", 5, 3, null)
        );
        Mision misionHabilDonador = misionFactory.crearMision(
            null,
            "Hábil Donador",
            "Realiza 1 donación que supere 6 bienes.",
            "Manos a la obra",
            "Para la donación generosa: una sola entrega de siete bienes o más.",
            null,
            null,
            misionFactory.crearAtributoImpacto("CANTIDAD_BIENES"),
            // El umbral es exclusivo: "supera 6" significa 7 o más.
            misionFactory.crearOperacion("SUPERA_CANTIDAD", 1, 6, null)
        );
        Mision misionDonacionesExitosas = misionFactory.crearMision(
            null,
            "Donaciones Exitosas",
            "Logra 1 donación entregada a una entidad beneficiaria.",
            "Ayuda recibida",
            "Certifica que la donación llegó efectivamente a la entidad beneficiaria.",
            null,
            null,
            misionFactory.crearAtributoImpacto("ESTADO"),
            misionFactory.crearOperacion("COINCIDENCIAS", 1, null, "ENTREGADA")
        );

        // Guardar primero las misiones creadas
        repositorioMisiones.saveAll(List.of(
            misionPrimera, misionRacha, misionCompletitud,
            misionHabilDonador, misionDonacionesExitosas
        ));

        Categoria colaborador = new Categoria("Colaborador", null, 1, new ArrayList<>());
        Categoria sostenedor = new Categoria("Sostenedor", null, 2, new ArrayList<>());
        final Categoria transformador = new Categoria("Transformador", null, 3, new ArrayList<>());

        colaborador.agregarMision(misionPrimera);
        sostenedor.agregarMision(misionRacha);
        sostenedor.agregarMision(misionHabilDonador);

        transformador.agregarMision(misionRacha);
        transformador.agregarMision(misionCompletitud);
        transformador.agregarMision(misionHabilDonador);
        transformador.agregarMision(misionDonacionesExitosas);

        repositorioCategorias.saveAll(List.of(colaborador, sostenedor, transformador));
    }

        /** Quita URLs de ejemplo para que la imagen se asigne desde la respuesta de n8n. */
    private void actualizarUrlsDeInsigniasDeEjemplo() {
        List<Mision> misiones = repositorioMisiones.findAll();
        boolean cambio = false;
        for (Mision mision : misiones) {
            String url = mision.getInsigniaObjetivo().getUrlImagen();
            if (url != null && (url.startsWith("/img/badges/")
                    || url.startsWith("https://incentivos.example.edu.ar/img/"))) {
                mision.getInsigniaObjetivo().limpiarUrlImagen();
                cambio = true;
            }
        }
        if (cambio) {
            repositorioMisiones.saveAll(misiones);
        }
    }

    /** Alinea la regla sembrada de "Donaciones Exitosas" con el estado que informa donaciones-service al confirmar
     * la entrega. Las bases creadas antes de esta corrección quedaron esperando "RECIBIDA". */
    private void actualizarReglaDeDonacionesExitosas() {
        List<Mision> misiones = repositorioMisiones.findAll();
        boolean cambio = false;
        for (Mision mision : misiones) {
            if (mision.getIdAdmin() != null
                    || !"Donaciones Exitosas".equals(mision.getNombreMision())
                    || mision.getReglaDeProgreso() == null
                    || !(mision.getReglaDeProgreso().getOperacion()
                            instanceof CantidadCoincidencias coincidencias)
                    || coincidencias.getValorEsperado() == null
                    || !"RECIBIDA".equalsIgnoreCase(coincidencias.getValorEsperado().asText())) {
                continue;
            }
            coincidencias.actualizarValorEsperado(TextNode.valueOf("ENTREGADA"));
            cambio = true;
        }
        if (cambio) {
            repositorioMisiones.saveAll(misiones);
        }
    }
}
