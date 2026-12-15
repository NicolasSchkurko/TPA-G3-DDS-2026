package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.clients.IncentivosClient;
import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.incentivos.IncentivosAdminDTOs;
import ar.edu.utn.frba.ddsi.front.dto.PageResponse;
import ar.edu.utn.frba.ddsi.front.utils.PaginaAdmin;
import jakarta.servlet.http.HttpServletRequest;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Pantallas de administración de incentivos. Las operaciones administrativas se delegan a
 * incentivos-service con el identificador del administrador autenticado. */
@Controller
public class IncentivosAdminController {

    private static final Logger log = LoggerFactory.getLogger(IncentivosAdminController.class);

    private final IncentivosClient incentivosClient;
    private final DonacionesClient donacionesClient;

    public IncentivosAdminController(IncentivosClient incentivosClient,
                                     DonacionesClient donacionesClient) {
        this.incentivosClient = incentivosClient;
        this.donacionesClient = donacionesClient;
    }

    @GetMapping("/admin/incentivos")
    public String misiones(@AuthenticationPrincipal OidcUser usuario,
                           @RequestParam(name = "pageMisiones", defaultValue = "0") int pageMisiones,
                           @RequestParam(name = "qMisiones", required = false) String qMisiones,
                           @RequestParam(name = "pageCategorias", defaultValue = "0") int pageCategorias,
                           @RequestParam(name = "qCategorias", required = false) String qCategorias,
                           HttpServletRequest request,
                           Model model) {
        agregarDatosDelAdmin(usuario, model);
        int paginaM = Math.max(0, pageMisiones);
        int paginaC = Math.max(0, pageCategorias);
        int tamano = 10;
        PageResponse<IncentivosAdminDTOs.Mision> respuestaMisiones = incentivosClient
                .obtenerMisionesPagina(paginaM, tamano, qMisiones);
        PageResponse<IncentivosAdminDTOs.Categoria> respuestaCategorias = incentivosClient
                .obtenerCategoriasPagina(paginaC, tamano, qCategorias);
        PaginaAdmin<IncentivosAdminDTOs.Mision> paginaMisiones = PaginaAdmin.from(respuestaMisiones,
                paginaM, tamano, "pageMisiones", request);
        PaginaAdmin<IncentivosAdminDTOs.Categoria> paginaCategorias = PaginaAdmin.from(respuestaCategorias,
                paginaC, tamano, "pageCategorias", request);
        model.addAttribute("paginaMisiones", paginaMisiones);
        model.addAttribute("misiones", paginaMisiones.getContenido());
        model.addAttribute("paginaCategorias", paginaCategorias);
        model.addAttribute("categorias", paginaCategorias.getContenido());
        model.addAttribute("qMisiones", qMisiones != null ? qMisiones : "");
        model.addAttribute("qCategorias", qCategorias != null ? qCategorias : "");
        // Los modales de alta/edición necesitan todas las misiones, no solo la página visible.
        model.addAttribute("todasLasMisiones", incentivosClient.obtenerMisiones());
        Map<String, List<String>> catalogoBienes = donacionesClient.obtenerCatalogoCategorias();
        model.addAttribute("misionCategorias", catalogoBienes.keySet().stream()
                .filter(Objects::nonNull)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList());
        model.addAttribute("misionSubcategorias", catalogoBienes.values().stream()
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(Objects::nonNull)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList());
        model.addAttribute("misionEntidades", donacionesClient.obtenerEntidades().stream()
                .map(EntidadBeneficiariaDTO::getRazonSocial)
                .filter(nombre -> nombre != null && !nombre.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList());
        return "admin/incentivos-misiones";
    }

    @PostMapping("/admin/incentivos/misiones")
    public String crearMision(@ModelAttribute IncentivosAdminDTOs.Mision mision,
                              @AuthenticationPrincipal OidcUser usuario,
                              RedirectAttributes flash) {
        UUID idAdmin;
        try {
            idAdmin = UUID.fromString(usuario.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            log.error("El sub de Keycloak del administrador no es un UUID válido.");
            flash.addFlashAttribute("toastTipo", "error");
            flash.addFlashAttribute("toastMensaje",
                    "No se pudo identificar al administrador para guardar la misión.");
            return "redirect:/admin/incentivos";
        }

        try {
            incentivosClient.crearMision(idAdmin, mision);
            flash.addFlashAttribute("toastTipo", "success");
            flash.addFlashAttribute("toastMensaje", "La misión se creó correctamente.");
        } catch (RestClientException e) {
            log.error("No se pudo crear la misión desde incentivos-service: {}", e.getMessage());
            flash.addFlashAttribute("toastTipo", "error");
            flash.addFlashAttribute("toastMensaje",
                    "No se pudo crear la misión. Revisá los datos e intentá de nuevo.");
        }
        return "redirect:/admin/incentivos";
    }

    @PostMapping("/admin/incentivos/categorias")
    public String crearCategoria(@AuthenticationPrincipal OidcUser usuario,
                                 @RequestParam String nombre,
                                 @RequestParam(required = false) Integer posicionSecuencia,
                                 @RequestParam(required = false) List<UUID> misiones,
                                 RedirectAttributes redirectAttributes) {
        IncentivosAdminDTOs.Categoria categoria = nuevaCategoria(nombre, posicionSecuencia, misiones);
        try {
            incentivosClient.crearCategoria(categoria, idAdmin(usuario));
            notificar(redirectAttributes, "success", "La categoría se creó correctamente.");
        } catch (RestClientResponseException e) {
            notificarError(redirectAttributes, e);
        }
        return "redirect:/admin/incentivos#categorias";
    }

    @PostMapping("/admin/incentivos/categorias/{id}")
    public String actualizarCategoria(@PathVariable UUID id,
                                      @AuthenticationPrincipal OidcUser usuario,
                                      @RequestParam String nombre,
                                      @RequestParam(required = false) Integer posicionSecuencia,
                                      @RequestParam(required = false) List<UUID> misiones,
                                      RedirectAttributes redirectAttributes) {
        IncentivosAdminDTOs.Categoria categoria = nuevaCategoria(nombre, posicionSecuencia, misiones);
        try {
            incentivosClient.actualizarCategoria(id, categoria, idAdmin(usuario));
            notificar(redirectAttributes, "success", "La categoría se actualizó correctamente.");
        } catch (RestClientResponseException e) {
            notificarError(redirectAttributes, e);
        }
        return "redirect:/admin/incentivos#categorias";
    }

    @PostMapping("/admin/incentivos/categorias/{id}/eliminar")
    public String eliminarCategoria(@PathVariable UUID id,
                                    @AuthenticationPrincipal OidcUser usuario,
                                    RedirectAttributes redirectAttributes) {
        try {
            incentivosClient.eliminarCategoria(id, idAdmin(usuario));
            notificar(redirectAttributes, "success", "La categoría se eliminó correctamente.");
        } catch (RestClientResponseException e) {
            notificarError(redirectAttributes, e, "eliminar");
        }
        return "redirect:/admin/incentivos#categorias";
    }

    @PostMapping("/admin/incentivos/misiones/{id}")
    public String actualizarMision(@PathVariable UUID id,
                                   @ModelAttribute IncentivosAdminDTOs.Mision mision,
                                   @AuthenticationPrincipal OidcUser usuario,
                                   RedirectAttributes flash) {
        UUID idAdmin;
        try {
            idAdmin = UUID.fromString(usuario.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            log.error("El sub de Keycloak del administrador no es un UUID válido.");
            flash.addFlashAttribute("toastTipo", "error");
            flash.addFlashAttribute("toastMensaje",
                    "No se pudo identificar al administrador para guardar la misión.");
            return "redirect:/admin/incentivos";
        }

        try {
            incentivosClient.actualizarMision(idAdmin, id, mision);
            flash.addFlashAttribute("toastTipo", "success");
            flash.addFlashAttribute("toastMensaje", "La misión se actualizó correctamente.");
        } catch (RestClientException e) {
            log.error("No se pudo actualizar la misión {} desde incentivos-service: {}", id, e.getMessage());
            flash.addFlashAttribute("toastTipo", "error");
            flash.addFlashAttribute("toastMensaje",
                    "No se pudo actualizar la misión. Revisá los datos e intentá de nuevo.");
        }
        return "redirect:/admin/incentivos";
    }

    @PostMapping("/admin/incentivos/misiones/{id}/eliminar")
    public String eliminarMision(@PathVariable UUID id,
                                 @AuthenticationPrincipal OidcUser usuario,
                                 RedirectAttributes flash) {
        try {
            incentivosClient.eliminarMision(idAdmin(usuario), id);
            flash.addFlashAttribute("toastTipo", "success");
            flash.addFlashAttribute("toastMensaje", "La misión se dio de baja correctamente.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.error("No se pudo identificar al administrador para eliminar la misión {}: {}",
                    id, e.getMessage());
            flash.addFlashAttribute("toastTipo", "error");
            flash.addFlashAttribute("toastMensaje",
                    "No se pudo identificar al administrador para eliminar la misión.");
        } catch (RestClientResponseException e) {
            log.warn("No se pudo eliminar la misión {} desde incentivos-service ({}): {}",
                    id, e.getStatusCode(), e.getResponseBodyAsString());
            flash.addFlashAttribute("toastTipo", "error");
            flash.addFlashAttribute("toastMensaje",
                    "No se pudo dar de baja la misión. " + e.getResponseBodyAsString());
        }
        return "redirect:/admin/incentivos";
    }

    @GetMapping("/admin/incentivos/rankings")
    public String rankings(@RequestParam(value = "periodo", required = false) String periodo,
                           @RequestParam(name = "q", required = false) String q,
                           @RequestParam(name = "page", defaultValue = "0") int page,
                           @RequestParam(name = "pageParticipantes", defaultValue = "0") int pageParticipantes,
                           @AuthenticationPrincipal OidcUser usuario,
                           HttpServletRequest request,
                           Model model) {
        agregarDatosDelAdmin(usuario, model);

        int pagina = Math.max(0, page);
        int paginaPart = Math.max(0, pageParticipantes);
        int tamano = 10;
        PageResponse<IncentivosAdminDTOs.RankingMes> respuesta = incentivosClient
                .obtenerRankingsPagina(pagina, tamano, q);
        List<IncentivosAdminDTOs.RankingMes> rankings = respuesta != null && respuesta.getContent() != null
                ? respuesta.getContent() : List.of();
        PaginaAdmin<IncentivosAdminDTOs.RankingMes> paginaRankings = PaginaAdmin.from(respuesta,
                pagina, tamano, "page", request);

        IncentivosAdminDTOs.RankingMes seleccionado = rankings.stream()
                .filter(r -> Objects.equals(r.getPeriodo(), periodo))
                .findFirst()
                .orElse(null);
        if (seleccionado == null && periodo != null && !periodo.isBlank()) {
            PageResponse<IncentivosAdminDTOs.RankingMes> busqueda = incentivosClient
                    .obtenerRankingsPagina(0, 1, periodo);
            if (busqueda != null && busqueda.getContent() != null) {
                seleccionado = busqueda.getContent().stream()
                        .filter(r -> Objects.equals(r.getPeriodo(), periodo))
                        .findFirst()
                        .orElse(null);
            }
        }
        if (seleccionado != null) {
            IncentivosAdminDTOs.RankingMes detalle =
                    incentivosClient.obtenerRankingPagina(seleccionado.getIdRanking(), paginaPart, tamano);
            if (detalle != null) {
                if (detalle.getPeriodo() == null) {
                    detalle.setPeriodo(seleccionado.getPeriodo());
                }
                seleccionado = detalle;
            }
        }

        boolean vigente = seleccionado != null
                && YearMonth.now().toString().equals(seleccionado.getPeriodo());

        List<IncentivosAdminDTOs.RankingMes> todos = incentivosClient.obtenerRankings();
        String periodosExistentes = (todos != null ? todos : List.<IncentivosAdminDTOs.RankingMes>of()).stream()
                .map(IncentivosAdminDTOs.RankingMes::getPeriodo)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(","));

        PaginaAdmin<IncentivosAdminDTOs.RankingItem> paginaParticipantes = null;
        if (seleccionado != null) {
            List<IncentivosAdminDTOs.RankingItem> items = seleccionado.getRanking() != null
                    ? seleccionado.getRanking() : List.of();
            long total = seleccionado.getParticipantes() != null ? seleccionado.getParticipantes() : items.size();
            paginaParticipantes = PaginaAdmin.fromElementos(items, paginaPart, tamano, total,
                    "pageParticipantes", request);
            model.addAttribute("paginaParticipantes", paginaParticipantes);
        }

        model.addAttribute("periodoActual", YearMonth.now().toString());
        model.addAttribute("paginaRankings", paginaRankings);
        model.addAttribute("rankings", rankings);
        model.addAttribute("seleccionado", seleccionado);
        model.addAttribute("vigente", vigente);
        model.addAttribute("periodosExistentes", periodosExistentes);
        model.addAttribute("q", q != null ? q : "");
        model.addAttribute("pageParticipantes", paginaPart);

        return "admin/incentivos-rankings";
    }

    @PostMapping("/admin/incentivos/rankings")
    public String crearRanking(@RequestParam YearMonth periodo,
                               @AuthenticationPrincipal OidcUser usuario,
                               RedirectAttributes redirect) {
        try {
            UUID idAdmin = UUID.fromString(usuario.getSubject());
            incentivosClient.crearRanking(periodo, idAdmin);
            redirect.addFlashAttribute("toastTipo", "success");
            redirect.addFlashAttribute("toastMensaje",
                    "Ranking mensual " + periodo + " generado correctamente.");
        } catch (RestClientResponseException e) {
            log.error("incentivos-service rechazó el ranking del período {} con estado {}",
                    periodo, e.getStatusCode(), e);
            informarErrorCreacionRanking(redirect);
        } catch (RestClientException | IllegalArgumentException e) {
            log.error("No se pudo generar el ranking del período {}", periodo, e);
            informarErrorCreacionRanking(redirect);
        }
        redirect.addAttribute("periodo", periodo);
        return "redirect:/admin/incentivos/rankings";
    }

    @PostMapping("/admin/incentivos/rankings/{idRanking}/eliminar")
    public String eliminarRanking(@PathVariable UUID idRanking,
                                  @RequestParam(required = false) YearMonth periodo,
                                  @AuthenticationPrincipal OidcUser usuario,
                                  RedirectAttributes redirect) {
        try {
            UUID idAdmin = UUID.fromString(usuario.getSubject());
            incentivosClient.eliminarRanking(idRanking, idAdmin);
            redirect.addFlashAttribute("toastTipo", "success");
            redirect.addFlashAttribute("toastMensaje", "El ranking se eliminó correctamente.");
        } catch (RestClientResponseException e) {
            log.error("incentivos-service rechazó la eliminación del ranking {} con estado {}",
                    idRanking, e.getStatusCode(), e);
            informarErrorEliminacionRanking(redirect);
        } catch (RestClientException | IllegalArgumentException e) {
            log.error("No se pudo eliminar el ranking {}", idRanking, e);
            informarErrorEliminacionRanking(redirect);
        }
        if (periodo != null) {
            redirect.addAttribute("periodo", periodo);
        }
        return "redirect:/admin/incentivos/rankings";
    }

    private static void informarErrorCreacionRanking(RedirectAttributes redirect) {
        redirect.addFlashAttribute("toastTipo", "error");
        redirect.addFlashAttribute("toastMensaje",
                "No se pudo generar el ranking. Verificá que el período no sea futuro y que no exista ya.");
    }

    private static void informarErrorEliminacionRanking(RedirectAttributes redirect) {
        redirect.addFlashAttribute("toastTipo", "error");
        redirect.addFlashAttribute("toastMensaje",
                "No se pudo eliminar el ranking. Actualizá la página e intentá nuevamente.");
    }

    private void agregarDatosDelAdmin(OidcUser usuario, Model model) {
        if (usuario == null) {
            model.addAttribute("nombre", "");
            model.addAttribute("apellido", "");
            model.addAttribute("rol", "Usuario");
            return;
        }

        model.addAttribute("nombre", usuario.getGivenName());
        model.addAttribute("apellido", usuario.getFamilyName());
        model.addAttribute("username", usuario.getPreferredUsername());

        boolean esAdministrador = usuario.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        model.addAttribute("rol", esAdministrador ? "Administrador" : "Usuario");
    }

    private static IncentivosAdminDTOs.Categoria nuevaCategoria(String nombre,
                                                                Integer posicionSecuencia,
                                                                List<UUID> misiones) {
        IncentivosAdminDTOs.Categoria categoria = new IncentivosAdminDTOs.Categoria();
        categoria.setNombre(nombre.trim());
        categoria.setPosicionSecuencia(posicionSecuencia);
        categoria.setMisiones(misiones == null ? List.of() : misiones);
        return categoria;
    }

    private static UUID idAdmin(OidcUser usuario) {
        if (usuario == null || usuario.getSubject() == null || usuario.getSubject().isBlank()) {
            throw new IllegalStateException("No se pudo identificar al administrador autenticado.");
        }
        return UUID.fromString(usuario.getSubject());
    }

    private static void notificarError(RedirectAttributes attributes, RestClientResponseException error) {
        notificarError(attributes, error, "guardar");
    }

    private static void notificarError(RedirectAttributes attributes,
                                       RestClientResponseException error,
                                       String accion) {
        String detalle = error.getResponseBodyAsString();
        notificar(attributes, "error", detalle == null || detalle.isBlank()
                ? "No se pudo " + accion + " la categoría (" + error.getStatusCode() + ")."
                : "No se pudo " + accion + " la categoría: " + detalle);
    }

    private static void notificar(RedirectAttributes attributes, String tipo, String mensaje) {
        attributes.addFlashAttribute("toastTipo", tipo);
        attributes.addFlashAttribute("toastMensaje", mensaje);
    }
}
