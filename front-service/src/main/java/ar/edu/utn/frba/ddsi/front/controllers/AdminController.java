package ar.edu.utn.frba.ddsi.front.controllers;


import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.clients.ConfiguracionApiClient;
import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.clients.LogisticasClient;
import ar.edu.utn.frba.ddsi.front.clients.NotificacionesServicioClient;
import ar.edu.utn.frba.ddsi.front.services.AdminResumenService;
import ar.edu.utn.frba.ddsi.front.services.ConfiguracionVista;
import ar.edu.utn.frba.ddsi.front.services.ReiniciadorFront;
import ar.edu.utn.frba.ddsi.front.services.SeguimientoTokenService;
import ar.edu.utn.frba.ddsi.front.dto.BienDonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.CamionDTO;
import ar.edu.utn.frba.ddsi.front.dto.ChoferDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.EdicionDonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.FormularioDonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.FormularioDonanteDTO;
import ar.edu.utn.frba.ddsi.front.dto.FormularioEntidadDTO;
import ar.edu.utn.frba.ddsi.front.dto.logistica.LogisticaDTOs;
import ar.edu.utn.frba.ddsi.front.dto.MediosContactoDTO;
import ar.edu.utn.frba.ddsi.front.dto.PersonaDonanteDTO;
import ar.edu.utn.frba.ddsi.front.dto.RepresentanteDTO;
import ar.edu.utn.frba.ddsi.front.dto.ResultadoMatchmakingDTO;
import ar.edu.utn.frba.ddsi.front.dto.PageResponse;
import ar.edu.utn.frba.ddsi.front.utils.PaginaAdmin;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Controller
public class AdminController {

    private static final Logger log = LoggerFactory.getLogger(AdminController.class);

    private final LogisticasClient logisticasClient;
    private final DonacionesClient donacionesClient;
    private final AdminResumenService adminResumenService;
    private final SeguimientoTokenService seguimientoTokenService;
    private final KeycloakRegistrationClient keycloakRegistrationClient;
    private final NotificacionesServicioClient notificacionesServicioClient;
    private final String frontBaseUrl;
    private final String metricasUrl;
    private final ConfiguracionApiClient configuracionApiClient;
    private final ReiniciadorFront reiniciadorFront;

    @org.springframework.beans.factory.annotation.Autowired
    public AdminController(LogisticasClient logisticasClient, DonacionesClient donacionesClient,
                          AdminResumenService adminResumenService, SeguimientoTokenService seguimientoTokenService,
                          KeycloakRegistrationClient keycloakRegistrationClient,
                          NotificacionesServicioClient notificacionesServicioClient,
                          ConfiguracionApiClient configuracionApiClient,
                          ReiniciadorFront reiniciadorFront,
                          @Value("${front.base-url:http://localhost:8080}") String frontBaseUrl,
                          @Value("${app.metricas.url:http://localhost:3000}") String metricasUrl) {
        this.logisticasClient = logisticasClient;
        this.donacionesClient = donacionesClient;
        this.adminResumenService = adminResumenService;
        this.seguimientoTokenService = seguimientoTokenService;
        this.keycloakRegistrationClient = keycloakRegistrationClient;
        this.notificacionesServicioClient = notificacionesServicioClient;
        this.configuracionApiClient = configuracionApiClient;
        this.reiniciadorFront = reiniciadorFront;
        this.frontBaseUrl = frontBaseUrl;
        this.metricasUrl = metricasUrl;
    }

    /** Constructor para tests que no necesitan la URL de métricas. */
    public AdminController(LogisticasClient logisticasClient, DonacionesClient donacionesClient,
                          AdminResumenService adminResumenService, SeguimientoTokenService seguimientoTokenService,
                          KeycloakRegistrationClient keycloakRegistrationClient,
                          NotificacionesServicioClient notificacionesServicioClient,
                          String frontBaseUrl) {
        this(logisticasClient, donacionesClient, adminResumenService, seguimientoTokenService,
                keycloakRegistrationClient, notificacionesServicioClient, null, null, frontBaseUrl,
                "http://localhost:3000");
    }

    @GetMapping("/admin")
    public String mostrarAdmin(
            @AuthenticationPrincipal OidcUser usuario,
            Model model) {

        agregarDatosDelAdmin(usuario, model);
        model.addAttribute("resumen", adminResumenService.obtenerResumen());
        model.addAttribute("metricasUrl", metricasUrl);
        return "admin/admin-landing";
    }

    // Configuraciones generales

    public record SeccionConfig(String id, String titulo, String descripcion,
                                List<ConfiguracionVista.Item> items, String error) {
    }

    public record ServicioPanel(String id, String nombre, String descripcion) {
    }

    @GetMapping("/admin/configuraciones")
    public String mostrarConfiguraciones(@AuthenticationPrincipal OidcUser usuario, Model model) {
        agregarDatosDelAdmin(usuario, model);
        List<SeccionConfig> secciones = List.of(
                cargarSeccion("incentivos", "Incentivos",
                        "Estrategia de destacadas, horarios de misiones y rankings, y outbox de reintentos."),
                cargarSeccion("donaciones", "Donaciones",
                        "Algoritmos del asignador, inactividad de donantes, geocoding y matchmaking."),
                cargarSeccion("logisticas", "Logística",
                        "Depósito, horario de planificación de rutas y reintentos del listener."),
                cargarSeccion("notificaciones", "Alertas y reintentos",
                        "Mails que reciben las alertas de Alertmanager y políticas de reintento."));
        model.addAttribute("secciones", secciones);
        model.addAttribute("servicios", List.of(
                new ServicioPanel("incentivos", "Incentivos", "Destacadas, misiones, rankings y outbox."),
                new ServicioPanel("donaciones", "Donaciones", "Matchmaking, geocoding y notificaciones de inactividad."),
                new ServicioPanel("logisticas", "Logística", "Rutas, entregas y depósito."),
                new ServicioPanel("notificaciones", "Notificaciones", "Avisos por n8n y alertas de Alertmanager."),
                new ServicioPanel("front", "Front (esta aplicación)",
                        "Al reiniciarlo se cierran todas las sesiones: hay que volver a loguearse.")));
        return "admin/configuraciones";
    }

    private SeccionConfig cargarSeccion(String id, String titulo, String descripcion) {
        if (configuracionApiClient == null) {
            return new SeccionConfig(id, titulo, descripcion, List.of(),
                    "Sin cliente de configuración disponible.");
        }
        try {
            List<ConfiguracionVista.Item> items = configuracionApiClient.listar(id).stream()
                    .map(ConfiguracionVista::desde)
                    .toList();
            return new SeccionConfig(id, titulo, descripcion, items, null);
        } catch (Exception e) {
            log.warn("No se pudo leer la configuración de {}: {}", id, e.getMessage());
            return new SeccionConfig(id, titulo, descripcion, List.of(),
                    "No se pudo leer la configuración: " + e.getMessage());
        }
    }

    @PostMapping("/admin/configuraciones/{seccion}")
    public String guardarConfiguracion(@PathVariable String seccion,
                                       @RequestParam Map<String, String> campos,
                                       RedirectAttributes redirect) {
        try {
            configuracionApiClient.guardar(seccion, ConfiguracionVista.aplicar(campos));
            redirect.addFlashAttribute("exito", "Configuración de " + seccion + " guardada.");
        } catch (Exception e) {
            log.error("No se pudo guardar la configuración de {}: {}", seccion, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo guardar la configuración: " + e.getMessage());
        }
        return "redirect:/admin/configuraciones";
    }

    @PostMapping("/admin/servicios/{servicio}/reiniciar")
    public String reiniciarServicio(@PathVariable String servicio, RedirectAttributes redirect) {
        try {
            if ("front".equals(servicio)) {
                reiniciadorFront.reiniciar();
                redirect.addFlashAttribute("exito",
                        "Reinicio del front iniciado. La sesión se cerrará y el panel vuelve en ~90 segundos.");
            } else {
                configuracionApiClient.reiniciar(servicio);
                redirect.addFlashAttribute("exito",
                        "Reinicio de " + servicio + " iniciado. Vuelve a estar disponible en ~90 segundos.");
            }
        } catch (Exception e) {
            log.error("No se pudo reiniciar {}: {}", servicio, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo reiniciar " + servicio + ": " + e.getMessage());
        }
        return "redirect:/admin/configuraciones";
    }

    @GetMapping("/camiones")
    public String listarCamionesLegacy() {
        return "redirect:/admin/logistica#camiones";
    }

    @GetMapping("/admin/logistica")
    public String mostrarLogistica(
            @RequestParam(name = "pageCamiones", defaultValue = "0") int pageCamiones,
            @RequestParam(name = "qCamiones", required = false) String qCamiones,
            @RequestParam(name = "disponibleCamiones", required = false) String disponibleCamiones,
            @RequestParam(name = "pageChoferes", defaultValue = "0") int pageChoferes,
            @RequestParam(name = "qChoferes", required = false) String qChoferes,
            @RequestParam(name = "disponibleChoferes", required = false) String disponibleChoferes,
            HttpServletRequest request,
            Model model) {
        int pageC = normalizarPagina(pageCamiones);
        int pageCh = normalizarPagina(pageChoferes);
        Boolean disponibleC = parseBooleano(disponibleCamiones);
        Boolean disponibleCh = parseBooleano(disponibleChoferes);

        PageResponse<CamionDTO> respuestaCamiones = logisticasClient.obtenerCamionesPagina(
                pageC, TAMANO_PAGINA_ADMIN, qCamiones, disponibleC);
        PageResponse<ChoferDTO> respuestaChoferes = logisticasClient.obtenerChoferesPagina(
                pageCh, TAMANO_PAGINA_ADMIN, qChoferes, disponibleCh);

        PaginaAdmin<CamionDTO> paginaCamiones = PaginaAdmin.from(respuestaCamiones, pageC,
                TAMANO_PAGINA_ADMIN, "pageCamiones", request);
        PaginaAdmin<ChoferDTO> paginaChoferes = PaginaAdmin.from(respuestaChoferes, pageCh,
                TAMANO_PAGINA_ADMIN, "pageChoferes", request);

        Map<String, String> rutasActivasPorPatente = new LinkedHashMap<>();
        Map<UUID, String> rutasActivasPorChofer = new LinkedHashMap<>();
        List<LogisticaDTOs.Ruta> rutasActivas = logisticasClient.obtenerRutasActivas();
        if (rutasActivas != null) {
            for (LogisticaDTOs.Ruta ruta : rutasActivas) {
                if (ruta == null || ruta.getCamionAsignado() == null) {
                    continue;
                }
                String etiqueta = ruta.getEstado() != null
                        ? ruta.estadoEtiqueta().toLowerCase(Locale.ROOT)
                        : "activa";
                if (ruta.getCamionAsignado().getPatente() != null) {
                    rutasActivasPorPatente.put(ruta.getCamionAsignado().getPatente().toUpperCase(Locale.ROOT), etiqueta);
                }
                if (ruta.getCamionAsignado().getIdChofer() != null) {
                    rutasActivasPorChofer.put(ruta.getCamionAsignado().getIdChofer(), etiqueta);
                }
            }
        }

        model.addAttribute("paginaCamiones", paginaCamiones);
        model.addAttribute("camiones", paginaCamiones.getContenido());
        model.addAttribute("paginaChoferes", paginaChoferes);
        model.addAttribute("choferes", paginaChoferes.getContenido());
        model.addAttribute("rutasActivasPorPatente", rutasActivasPorPatente);
        model.addAttribute("rutasActivasPorChofer", rutasActivasPorChofer);
        model.addAttribute("qCamiones", qCamiones != null ? qCamiones : "");
        model.addAttribute("qChoferes", qChoferes != null ? qChoferes : "");
        model.addAttribute("disponibleCamiones", disponibleCamiones != null ? disponibleCamiones : "");
        model.addAttribute("disponibleChoferes", disponibleChoferes != null ? disponibleChoferes : "");
        return "admin/logistica";
    }

    @GetMapping("/admin/camiones")
    public String listarCamiones() {
        // La lista vive en Logística; se conserva la URL por compatibilidad.
        return "redirect:/admin/logistica#camiones";
    }

    @GetMapping("/admin/camiones/nuevo")
    public String nuevoCamion(Model model) {
        model.addAttribute("camion", new CamionDTO());
        model.addAttribute("edicion", false);
        return "admin/camion-formulario";
    }

    @PostMapping("/admin/camiones/nuevo")
    public String crearCamion(@ModelAttribute CamionDTO camion, RedirectAttributes redirect) {
        try {
            logisticasClient.crearCamion(camion);
            redirect.addFlashAttribute("exito", "Camión registrado correctamente.");
        } catch (Exception e) {
            log.error("Falló el alta del camión: {}", e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo registrar el camión: " + e.getMessage());
        }
        return "redirect:/admin/logistica#camiones";
    }

    @GetMapping("/admin/camiones/{patente}/editar")
    public String editarCamion(@PathVariable String patente, Model model, RedirectAttributes redirect) {
        // Se busca en el listado porque el backend no expone un GET amigable para el front.
        CamionDTO camion = logisticasClient.obtenerCamiones().stream()
                .filter(c -> patente.equalsIgnoreCase(c.getPatente()))
                .findFirst().orElse(null);
        if (camion == null) {
            redirect.addFlashAttribute("error", "No encontramos el camión que querés editar.");
            return "redirect:/admin/logistica#camiones";
        }
        model.addAttribute("camion", camion);
        model.addAttribute("edicion", true);
        model.addAttribute("patente", patente);
        model.addAttribute("estadoRutaActiva", estadoRutaActivaDeCamion(patente));
        return "admin/camion-formulario";
    }

    private String estadoRutaActivaDeCamion(String patente) {
        if (patente == null || patente.isBlank()) {
            return null;
        }
        List<LogisticaDTOs.Ruta> activas = logisticasClient.obtenerRutasActivas();
        if (activas == null) {
            return null;
        }
        for (LogisticaDTOs.Ruta ruta : activas) {
            if (ruta != null && ruta.getCamionAsignado() != null
                    && ruta.getCamionAsignado().getPatente() != null
                    && ruta.getCamionAsignado().getPatente().equalsIgnoreCase(patente)) {
                return ruta.getEstado() != null ? ruta.estadoEtiqueta().toLowerCase(Locale.ROOT) : "activa";
            }
        }
        return null;
    }

    @PostMapping("/admin/camiones/{patente}/actualizar")
    public String actualizarCamion(@PathVariable String patente, @ModelAttribute CamionDTO camion, RedirectAttributes redirect) {
        camion.setPatente(patente);
        try {
            logisticasClient.actualizarCamion(patente, camion);
            redirect.addFlashAttribute("exito", "Camión actualizado correctamente.");
        } catch (Exception e) {
            log.error("Falló la actualización del camión {}: {}", patente, e.getMessage());
            redirect.addFlashAttribute("error", mensajeDeError(e, "No se pudo actualizar el camión"));
        }
        return "redirect:/admin/logistica#camiones";
    }

    @PostMapping("/admin/camiones/{patente}/eliminar")
    public String eliminarCamion(@PathVariable String patente, RedirectAttributes redirect) {
        try {
            logisticasClient.eliminarCamion(patente);
            redirect.addFlashAttribute("exito", "Camión eliminado correctamente.");
        } catch (Exception e) {
            log.error("Falló la baja del camión {}: {}", patente, e.getMessage());
            redirect.addFlashAttribute("error", mensajeDeError(e, "No se pudo eliminar el camión"));
        }
        return "redirect:/admin/logistica#camiones";
    }

    @PostMapping("/admin/camiones/{patente}/estado")
    public String cambiarEstadoCamion(@PathVariable String patente,
                                      @RequestParam(name = "disponible", defaultValue = "true") boolean disponible,
                                      RedirectAttributes redirect) {
        try {
            logisticasClient.cambiarDisponibilidad(patente, disponible);
            redirect.addFlashAttribute("exito", "Disponibilidad actualizada.");
        } catch (Exception e) {
            log.error("Falló el cambio de estado del camión {}: {}", patente, e.getMessage());
            redirect.addFlashAttribute("error", mensajeDeError(e, "No se pudo cambiar la disponibilidad"));
        }
        return "redirect:/admin/logistica#camiones";
    }

    @GetMapping("/admin/choferes")
    public String listarChoferes() {
        // La lista vive en Logística; se conserva la URL por compatibilidad.
        return "redirect:/admin/logistica#choferes";
    }

    @GetMapping("/admin/choferes/nuevo")
    public String nuevoChofer(Model model) {
        ChoferDTO chofer = new ChoferDTO();
        chofer.setDisponible(true);
        chofer.setActivo(true);
        model.addAttribute("chofer", chofer);
        model.addAttribute("edicion", false);
        return "admin/chofer-formulario";
    }

    @PostMapping("/admin/choferes/nuevo")
    public String crearChofer(@ModelAttribute ChoferDTO chofer, Model model, RedirectAttributes redirect) {
        String email = chofer.getEmail() == null ? "" : chofer.getEmail().trim().toLowerCase(Locale.ROOT);
        if (email.isBlank()) {
            return formularioChoferConError(chofer, model,
                    "El email es obligatorio: se usa para crear la cuenta y enviarle la contraseña temporal.");
        }
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return formularioChoferConError(chofer, model, "Ingresá un email válido.");
        }
        chofer.setEmail(email);

        if (keycloakRegistrationClient.existeUsuarioConEmail(email)
                || keycloakRegistrationClient.existeUsuarioConUsername(email)) {
            return formularioChoferConError(chofer, model,
                    "Ya existe una cuenta con ese email. Usá otro email o agregá el rol CHOFER a la cuenta existente.");
        }

        String password = generarPasswordTemporal();
        String userId = null;
        ChoferDTO creado = null;
        try {
            String nombre = chofer.getNombre() == null ? "" : chofer.getNombre().trim();
            String[] partes = nombre.split("\\s+", 2);
            String firstName = partes.length > 0 && !partes[0].isBlank() ? partes[0] : email;
            String lastName = partes.length > 1 ? partes[1] : "";

            userId = keycloakRegistrationClient.crearUsuarioTemporal(
                    email, password, email, "CHOFER", firstName, lastName);
            creado = logisticasClient.crearChofer(chofer);

            boolean enviado = notificacionesServicioClient.enviarEmail(
                    email,
                    "Tu cuenta de chofer en DonaTrack",
                    cuerpoCredenciales(nombre, email, password));
            if (!enviado) {
                throw new IllegalStateException("No se pudo enviar el email con las credenciales.");
            }

            redirect.addFlashAttribute("exito",
                    "Chofer registrado. Enviamos las credenciales temporales a " + email + ".");
        } catch (Exception e) {
            if (creado != null && creado.getIdChofer() != null) {
                try {
                    logisticasClient.eliminarChofer(creado.getIdChofer());
                } catch (Exception rollback) {
                    log.warn("No se pudo revertir el chofer {}: {}", creado.getIdChofer(), rollback.getMessage());
                }
            }
            if (userId != null) {
                try {
                    keycloakRegistrationClient.eliminarUsuario(userId);
                } catch (Exception rollback) {
                    log.warn("No se pudo revertir el usuario Keycloak {}: {}", userId, rollback.getMessage());
                }
            }
            log.error("Falló el alta del chofer {}: {}", email, e.getMessage());
            return formularioChoferConError(chofer, model,
                    "No se pudo registrar el chofer: " + e.getMessage());
        }
        return "redirect:/admin/logistica#choferes";
    }

    private String formularioChoferConError(ChoferDTO chofer, Model model, String mensaje) {
        model.addAttribute("error", mensaje);
        model.addAttribute("chofer", chofer);
        model.addAttribute("edicion", false);
        return "admin/chofer-formulario";
    }

    private static String generarPasswordTemporal() {
        final String mayusculas = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        final String minusculas = "abcdefghijkmnopqrstuvwxyz";
        final String digitos = "23456789";
        final String simbolos = "!@#$%&*";
        final String todos = mayusculas + minusculas + digitos + simbolos;
        SecureRandom random = new SecureRandom();
        char[] password = new char[12];
        password[0] = mayusculas.charAt(random.nextInt(mayusculas.length()));
        password[1] = minusculas.charAt(random.nextInt(minusculas.length()));
        password[2] = digitos.charAt(random.nextInt(digitos.length()));
        password[3] = simbolos.charAt(random.nextInt(simbolos.length()));
        for (int i = 4; i < password.length; i++) {
            password[i] = todos.charAt(random.nextInt(todos.length()));
        }
        for (int i = password.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char aux = password[i];
            password[i] = password[j];
            password[j] = aux;
        }
        return new String(password);
    }

    private String cuerpoCredenciales(String nombre, String email, String password) {
        return """
                Hola %s,

                Se creó tu cuenta de chofer en DonaTrack.

                Usuario: %s
                Contraseña temporal: %s

                Al iniciar sesión vas a tener que cambiarla.

                Ingresá en %s
                """.formatted(nombre, email, password, frontBaseUrl);
    }

    @GetMapping("/admin/choferes/{id}/editar")
    public String editarChofer(@PathVariable UUID id, Model model, RedirectAttributes redirect) {
        ChoferDTO chofer = logisticasClient.obtenerChoferes().stream()
                .filter(c -> id.equals(c.getIdChofer()))
                .findFirst().orElse(null);
        if (chofer == null) {
            redirect.addFlashAttribute("error", "No encontramos el chofer que querés editar.");
            return "redirect:/admin/logistica#choferes";
        }
        model.addAttribute("chofer", chofer);
        model.addAttribute("edicion", true);
        model.addAttribute("idChofer", id);
        return "admin/chofer-formulario";
    }

    @PostMapping("/admin/choferes/{id}/actualizar")
    public String actualizarChofer(@PathVariable UUID id, @ModelAttribute ChoferDTO chofer, RedirectAttributes redirect) {
        chofer.setIdChofer(id);
        try {
            logisticasClient.actualizarChofer(chofer);
            redirect.addFlashAttribute("exito", "Chofer actualizado correctamente.");
        } catch (Exception e) {
            log.error("Falló la actualización del chofer {}: {}", id, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo actualizar el chofer: " + e.getMessage());
        }
        return "redirect:/admin/logistica#choferes";
    }

    @PostMapping("/admin/choferes/{id}/eliminar")
    public String eliminarChofer(@PathVariable UUID id, RedirectAttributes redirect) {
        try {
            logisticasClient.eliminarChofer(id);
            redirect.addFlashAttribute("exito", "Chofer eliminado correctamente.");
        } catch (Exception e) {
            log.error("Falló la baja del chofer {}: {}", id, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo eliminar el chofer: " + e.getMessage());
        }
        return "redirect:/admin/logistica#choferes";
    }

    /** Dos vistas sobre la misma pantalla: por defecto el listado de rutas y, con ?vista=no-recibidas, las
     * entregas rechazadas para revisar y reingresar. */
    @GetMapping("/admin/rutas")
    public String mostrarRutas(@RequestParam(name = "vista", required = false) String vista,
                               @RequestParam(name = "page", defaultValue = "0") int page,
                               @RequestParam(name = "q", required = false) String q,
                               @RequestParam(name = "estado", required = false) String estado,
                               HttpServletRequest request,
                               Model model) {
        boolean vistaNoRecibidas = "no-recibidas".equalsIgnoreCase(vista);
        int paginaActual = normalizarPagina(page);
        model.addAttribute("vistaNoRecibidas", vistaNoRecibidas);
        model.addAttribute("q", q != null ? q : "");
        model.addAttribute("estado", estado != null ? estado : "");

        PageResponse<LogisticaDTOs.Bien> respuestaEntregas = vistaNoRecibidas
                ? logisticasClient.obtenerEntregasNoRecibidasPagina(paginaActual, TAMANO_PAGINA_ADMIN, q)
                : null;
        long totalNoRecibidas;
        if (vistaNoRecibidas) {
            totalNoRecibidas = totalDe(respuestaEntregas);
        } else {
            totalNoRecibidas = totalDe(logisticasClient.obtenerEntregasNoRecibidasPagina(0, 1, null));
        }
        model.addAttribute("totalEntregasNoRecibidas", totalNoRecibidas);

        if (vistaNoRecibidas) {
            PaginaAdmin<LogisticaDTOs.Bien> paginaEntregas = PaginaAdmin.from(respuestaEntregas,
                    paginaActual, TAMANO_PAGINA_ADMIN, "page", request);
            model.addAttribute("paginaEntregas", paginaEntregas);
            model.addAttribute("entregasNoRecibidas", paginaEntregas.getContenido());
            model.addAttribute("paginaRutas", null);
            model.addAttribute("rutas", List.of());
        } else {
            PageResponse<LogisticaDTOs.Ruta> respuestaRutas = logisticasClient.obtenerRutasPagina(
                    paginaActual, TAMANO_PAGINA_ADMIN, q, estado);
            PaginaAdmin<LogisticaDTOs.Ruta> paginaRutas = PaginaAdmin.from(respuestaRutas,
                    paginaActual, TAMANO_PAGINA_ADMIN, "page", request);
            List<LogisticaDTOs.Ruta> rutas = paginaRutas.getContenido();
            // Genera token opaco por ruta para el link público de seguimiento.
            for (LogisticaDTOs.Ruta r : rutas) {
                if (r.getIdRuta() == null) {
                    continue;
                }
                try {
                    r.setTokenSeguimiento(seguimientoTokenService.generar(r.getIdRuta()));
                } catch (Exception e) {
                    log.warn("No se pudo generar el token de seguimiento para la ruta {}: {}",
                            r.getIdRuta(), e.getMessage());
                    r.setTokenSeguimiento(null);
                }
            }
            model.addAttribute("paginaRutas", paginaRutas);
            model.addAttribute("rutas", rutas);
            model.addAttribute("paginaEntregas", null);
            model.addAttribute("entregasNoRecibidas", List.of());
            // Chofer y camión de cada ruta: la ruta solo trae la patente y el id del chofer.
            var choferes = logisticasClient.obtenerChoferes();
            model.addAttribute("choferesPorId", (choferes != null ? choferes : List.<ChoferDTO>of()).stream()
                    .filter(c -> c.getIdChofer() != null)
                    .collect(java.util.stream.Collectors.toMap(ChoferDTO::getIdChofer, c -> c, (a, b) -> a)));
            var camiones = logisticasClient.obtenerCamiones();
            model.addAttribute("camionesPorPatente", (camiones != null ? camiones : List.<CamionDTO>of()).stream()
                    .filter(c -> c.getPatente() != null)
                    .collect(java.util.stream.Collectors.toMap(c -> c.getPatente().toUpperCase(), c -> c, (a, b) -> a)));
        }
        return "admin/rutas";
    }

    @PostMapping("/admin/rutas/planificar")
    public String planificarRutas(RedirectAttributes redirect) {
        try {
            logisticasClient.planificarRutasManual();
            redirect.addFlashAttribute("exito", "Planificación manual iniciada. Las rutas se actualizan cuando el proveedor responda.");
        } catch (Exception e) {
            log.error("Falló la planificación manual de rutas: {}", e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo iniciar la planificación: " + e.getMessage());
        }
        return "redirect:/admin/rutas";
    }

    @GetMapping("/admin/entregas-no-recibidas")
    public String mostrarEntregasNoRecibidas() {
        // La vista vive dentro de Rutas; se conserva la URL por compatibilidad.
        return "redirect:/admin/rutas?vista=no-recibidas";
    }

    @PostMapping("/admin/entregas-no-recibidas/{id}/reingresar")
    public String reingresarEntrega(@PathVariable UUID id, RedirectAttributes redirect) {
        try {
            LogisticaDTOs.ActualizacionEntrega dto = new LogisticaDTOs.ActualizacionEntrega();
            dto.setEstado("PENDIENTE");
            logisticasClient.actualizarEstadoEntrega(id, dto);
            redirect.addFlashAttribute("exito", "Entrega reingresada a depósito.");
        } catch (Exception e) {
            log.error("Falló el reingreso de la entrega {}: {}", id, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo reingresar la entrega: " + e.getMessage());
        }
        return "redirect:/admin/rutas?vista=no-recibidas";
    }

    // Administración de donantes

    /** Listado paginado de donantes activos. */
    @GetMapping("/admin/donantes")
    public String mostrarDonantes(@AuthenticationPrincipal OidcUser usuario,
                                  @RequestParam(name = "page", defaultValue = "0") int page,
                                  @RequestParam(name = "q", required = false) String q,
                                  @RequestParam(name = "tipo", required = false) String tipo,
                                  HttpServletRequest request,
                                  Model model) {
        agregarDatosDelAdmin(usuario, model);
        int paginaActual = normalizarPagina(page);
        PageResponse<PersonaDonanteDTO> respuesta = donacionesClient.obtenerDonantesPagina(
                paginaActual, TAMANO_PAGINA_ADMIN, q, tipo);
        PaginaAdmin<PersonaDonanteDTO> paginaDonantes = PaginaAdmin.from(respuesta, paginaActual,
                TAMANO_PAGINA_ADMIN, "page", request);
        List<PersonaDonanteDTO> donantes = paginaDonantes.getContenido();
        donantes.forEach(this::completarContactoVisible);
        model.addAttribute("paginaDonantes", paginaDonantes);
        model.addAttribute("donantes", donantes);
        model.addAttribute("q", q != null ? q : "");
        model.addAttribute("tipo", tipo != null ? tipo : "");
        return "admin/donantes";
    }

    private void completarContactoVisible(PersonaDonanteDTO donante) {
        if (donante.getMedioPredeterminado() != null) {
            completarSegunTipo(donante, donante.getMedioPredeterminado());
        }
        if (donante.getMediosDeContacto() != null) {
            donante.getMediosDeContacto().forEach(medio -> completarSegunTipo(donante, medio));
        }
    }

    private void completarSegunTipo(PersonaDonanteDTO donante, MediosContactoDTO medio) {
        if (medio == null || medio.getTipo() == null || medio.getValor() == null) {
            return;
        }
        if ("EMAIL".equalsIgnoreCase(medio.getTipo()) && donante.getCorreoElectronico() == null) {
            donante.setCorreoElectronico(medio.getValor());
        } else if (("TELEFONO".equalsIgnoreCase(medio.getTipo()) || "WHATSAPP".equalsIgnoreCase(medio.getTipo()))
                && donante.getTelefono() == null) {
            donante.setTelefono(medio.getValor());
        }
    }

    @PostMapping("/admin/donantes/importar")
    public String importarDonantes(@RequestParam("archivo") MultipartFile archivo,
                                   @RequestParam(name = "mapeos", required = false) String mapeos,
                                   RedirectAttributes redirect) {
        if (archivo == null || archivo.isEmpty()) {
            redirect.addFlashAttribute("error", "Elegí un archivo CSV antes de importar.");
            return "redirect:/admin/donantes";
        }

        String nombreArchivo = archivo.getOriginalFilename();
        if (nombreArchivo != null && !nombreArchivo.toLowerCase().endsWith(".csv")) {
            redirect.addFlashAttribute("error",
                    "El archivo tiene que ser un .csv (recibimos '" + nombreArchivo + "').");
            return "redirect:/admin/donantes";
        }

        try {
            UUID importId = donacionesClient.importarDonantesCSV(archivo.getBytes(), nombreArchivo, mapeos);
            // La importación es asincrónica: se muestra una pantalla de progreso que consulta
            // el reporte hasta que el backend termina de procesar.
            if (importId != null) {
                return "redirect:/admin/donantes/importar/" + importId;
            }
            redirect.addFlashAttribute("exito", "Importación encolada. Actualizá el listado en unos segundos.");
        } catch (Exception e) {
            log.error("Falló la importación de donantes por CSV: {}", e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo importar el archivo: " + e.getMessage());
        }
        return "redirect:/admin/donantes";
    }

    @GetMapping("/admin/donantes/importar/{importId}")
    public String verImportacion(@PathVariable UUID importId, Model model) {
        model.addAttribute("importId", importId);
        model.addAttribute("reporte", donacionesClient.obtenerReporteImportacion(importId));
        return "admin/importar-reporte";
    }

    @GetMapping("/admin/donantes/importar/{importId}/estado")
    @ResponseBody
    public Map<String, Object> estadoImportacion(@PathVariable UUID importId) {
        Map<String, Object> reporte = donacionesClient.obtenerReporteImportacion(importId);
        return reporte != null ? reporte : Map.of("estado", "DESCONOCIDO");
    }

    /** Formulario de alta. Es una pantalla propia y no un modal porque son más de veinte campos más las
     * secciones repetibles de medios de contacto y representantes: no entran en un diálogo. */
    @GetMapping("/admin/donantes/nuevo")
    public String nuevoDonante(@RequestParam(name = "volverA", required = false) String volverA,
                               @AuthenticationPrincipal OidcUser usuario,
                               Model model) {
        agregarDatosDelAdmin(usuario, model);
        FormularioDonanteDTO formulario = new FormularioDonanteDTO();
        formulario.setTipoPersona("HUMANA");
        prepararFormulario(model, formulario, List.of(), List.of());
        model.addAttribute("edicion", false);
        model.addAttribute("accion", "/admin/donantes/nuevo");
        model.addAttribute("volverA", rutaInternaONull(volverA));
        return "admin/donante-formulario";
    }

    /** Pantalla a la que volver con el donante nuevo ya elegido. Lo manda el alta de donación cuando el admin no
     * reconoce al donador y lo registra desde ahí. */
    @PostMapping("/admin/donantes/nuevo")
    public String crearDonante(@RequestParam(name = "volverA", required = false) String volverA,
                               @AuthenticationPrincipal OidcUser usuario,
                               @ModelAttribute FormularioDonanteDTO formulario,
                               Model model,
                               RedirectAttributes redirect) {
        String destino = rutaInternaONull(volverA);
        try {
            UUID id = donacionesClient.crearDonante(formulario.aPayload());
            redirect.addFlashAttribute("exito", "Donante registrado correctamente.");
            if (destino != null) {
                // Vuelve al formulario que lo mandó acá con el donante nuevo preseleccionado.
                return "redirect:" + destino + (id != null ? "?donante=" + id : "");
            }
            return "redirect:/admin/donantes";
        } catch (Exception e) {
            log.error("Falló el registro de un donante: {}", e.getMessage());
            // Se repinta el formulario con lo que el admin había cargado en vez de redirigir,
            // para que no tenga que tipear todo de nuevo.
            agregarDatosDelAdmin(usuario, model);
            prepararFormulario(model, formulario,
                    formulario.mediosPrecargados(), formulario.representantesPrecargados());
            model.addAttribute("edicion", false);
            model.addAttribute("accion", "/admin/donantes/nuevo");
            model.addAttribute("volverA", destino);
            model.addAttribute("error", mensajeDeError(e, "No se pudo registrar el donante"));
            return "admin/donante-formulario";
        }
    }

    /** Acepta un destino de vuelta sólo si es una ruta del panel de administración. */
    private static String rutaInternaONull(String ruta) {
        if (ruta == null || ruta.isBlank()) {
            return null;
        }
        String limpia = ruta.trim();
        // "//host" es una URL protocol-relative y ":" abre la puerta a otros esquemas. Se rechazan
        // también "?" y "#" porque al destino se le agrega después ?donante=<id>.
        if (!limpia.startsWith("/admin/") || limpia.startsWith("//")
                || limpia.contains(":") || limpia.contains("\\")
                || limpia.contains("?") || limpia.contains("#")) {
            return null;
        }
        return limpia;
    }

    /** Formulario de edición con todos los datos modificables del donante ya cargados. */
    @GetMapping("/admin/donantes/{id}/editar")
    public String editarDonante(@PathVariable UUID id,
                                @AuthenticationPrincipal OidcUser usuario,
                                Model model,
                                RedirectAttributes redirect) {
        PersonaDonanteDTO donante = donacionesClient.obtenerDonantePorId(id);
        if (donante == null) {
            redirect.addFlashAttribute("error", "No encontramos al donante que querés editar.");
            return "redirect:/admin/donantes";
        }

        agregarDatosDelAdmin(usuario, model);
        prepararFormulario(model, FormularioDonanteDTO.desde(donante),
                donante.getMediosDeContacto(), donante.getRepresentantes());
        model.addAttribute("edicion", true);
        model.addAttribute("idDonante", id);
        model.addAttribute("accion", "/admin/donantes/" + id + "/actualizar");
        model.addAttribute("donante", donante);
        return "admin/donante-formulario";
    }

    @PostMapping("/admin/donantes/{id}/actualizar")
    public String actualizarDonante(@PathVariable UUID id,
                                    @AuthenticationPrincipal OidcUser usuario,
                                    @ModelAttribute FormularioDonanteDTO formulario,
                                    Model model,
                                    RedirectAttributes redirect) {
        try {
            donacionesClient.actualizarDonanteCampos(id, formulario.aPayload());
            redirect.addFlashAttribute("exito", "Donante actualizado correctamente.");
            return "redirect:/admin/donantes";
        } catch (Exception e) {
            log.error("Falló la actualización del donante {}: {}", id, e.getMessage());
            agregarDatosDelAdmin(usuario, model);
            prepararFormulario(model, formulario,
                    formulario.mediosPrecargados(), formulario.representantesPrecargados());
            model.addAttribute("edicion", true);
            model.addAttribute("idDonante", id);
            model.addAttribute("accion", "/admin/donantes/" + id + "/actualizar");
            model.addAttribute("error", mensajeDeError(e, "No se pudo actualizar el donante"));
            return "admin/donante-formulario";
        }
    }

    @PostMapping("/admin/donantes/{id}/eliminar")
    public String eliminarDonante(@PathVariable UUID id, RedirectAttributes redirect) {
        try {
            donacionesClient.eliminarDonante(id);
            redirect.addFlashAttribute("exito", "Donante eliminado correctamente.");
        } catch (Exception e) {
            log.error("Falló la baja del donante {}: {}", id, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo eliminar el donante: " + e.getMessage());
        }
        return "redirect:/admin/donantes";
    }

    // Administración de entidades beneficiarias

    /** Listado paginado de entidades activas. */
    @GetMapping("/admin/entidades")
    public String mostrarEntidades(@AuthenticationPrincipal OidcUser usuario,
                                   @RequestParam(name = "page", defaultValue = "0") int page,
                                   @RequestParam(name = "q", required = false) String q,
                                   @RequestParam(name = "conNecesidades", required = false) String conNecesidades,
                                   HttpServletRequest request,
                                   Model model) {
        agregarDatosDelAdmin(usuario, model);
        int paginaActual = normalizarPagina(page);
        Boolean filtroNecesidades = parseBooleano(conNecesidades);
        PageResponse<EntidadBeneficiariaDTO> respuesta = donacionesClient.obtenerEntidadesPagina(
                paginaActual, TAMANO_PAGINA_ADMIN, q, filtroNecesidades);
        PaginaAdmin<EntidadBeneficiariaDTO> paginaEntidades = PaginaAdmin.from(respuesta, paginaActual,
                TAMANO_PAGINA_ADMIN, "page", request);
        List<EntidadBeneficiariaDTO> entidades = paginaEntidades.getContenido();
        entidades.forEach(entidad -> entidad.setNecesidades(
                donacionesClient.obtenerNecesidadesDeEntidad(entidad.getId())));
        model.addAttribute("paginaEntidades", paginaEntidades);
        model.addAttribute("entidades", entidades);
        model.addAttribute("q", q != null ? q : "");
        model.addAttribute("conNecesidades", conNecesidades != null ? conNecesidades : "");
        return "admin/entidades";
    }

    @GetMapping("/admin/entidades/nuevo")
    public String nuevaEntidad(@AuthenticationPrincipal OidcUser usuario, Model model) {
        agregarDatosDelAdmin(usuario, model);
        FormularioEntidadDTO formulario = new FormularioEntidadDTO();
        formulario.setTipoJuridico("ONG");
        model.addAttribute("formulario", formulario);
        model.addAttribute("edicion", false);
        model.addAttribute("accion", "/admin/entidades/nuevo");
        return "admin/entidad-formulario";
    }

    @PostMapping("/admin/entidades/nuevo")
    public String crearEntidad(@AuthenticationPrincipal OidcUser usuario,
                               @ModelAttribute FormularioEntidadDTO formulario,
                               Model model,
                               RedirectAttributes redirect) {
        try {
            donacionesClient.crearEntidad(formulario.aPayload());
            redirect.addFlashAttribute("exito", "Entidad registrada correctamente.");
            return "redirect:/admin/entidades";
        } catch (Exception e) {
            log.error("Falló el registro de una entidad: {}", e.getMessage());
            // Se repinta el formulario con lo cargado en vez de redirigir, para no perder el tipeo.
            agregarDatosDelAdmin(usuario, model);
            model.addAttribute("formulario", formulario);
            model.addAttribute("edicion", false);
            model.addAttribute("accion", "/admin/entidades/nuevo");
            model.addAttribute("error", mensajeDeError(e, "No se pudo registrar la entidad"));
            return "admin/entidad-formulario";
        }
    }

    @GetMapping("/admin/entidades/{id}/editar")
    public String editarEntidad(@PathVariable UUID id,
                                @AuthenticationPrincipal OidcUser usuario,
                                Model model,
                                RedirectAttributes redirect) {
        EntidadBeneficiariaDTO entidad = donacionesClient.obtenerEntidadPorId(id);
        if (entidad == null) {
            redirect.addFlashAttribute("error", "No encontramos la entidad que querés editar.");
            return "redirect:/admin/entidades";
        }

        agregarDatosDelAdmin(usuario, model);
        model.addAttribute("formulario", FormularioEntidadDTO.desde(entidad));
        model.addAttribute("edicion", true);
        model.addAttribute("idEntidad", id);
        model.addAttribute("accion", "/admin/entidades/" + id + "/actualizar");
        model.addAttribute("entidad", entidad);
        return "admin/entidad-formulario";
    }

    @PostMapping("/admin/entidades/{id}/actualizar")
    public String actualizarEntidad(@PathVariable UUID id,
                                    @AuthenticationPrincipal OidcUser usuario,
                                    @ModelAttribute FormularioEntidadDTO formulario,
                                    Model model,
                                    RedirectAttributes redirect) {
        try {
            donacionesClient.actualizarEntidad(id, formulario.aPayload());
            redirect.addFlashAttribute("exito", "Entidad actualizada correctamente.");
            return "redirect:/admin/entidades";
        } catch (Exception e) {
            log.error("Falló la actualización de la entidad {}: {}", id, e.getMessage());
            agregarDatosDelAdmin(usuario, model);
            model.addAttribute("formulario", formulario);
            model.addAttribute("edicion", true);
            model.addAttribute("idEntidad", id);
            model.addAttribute("accion", "/admin/entidades/" + id + "/actualizar");
            model.addAttribute("error", mensajeDeError(e, "No se pudo actualizar la entidad"));
            return "admin/entidad-formulario";
        }
    }

    @PostMapping("/admin/entidades/{id}/eliminar")
    public String eliminarEntidad(@PathVariable UUID id, RedirectAttributes redirect) {
        try {
            donacionesClient.eliminarEntidad(id);
            redirect.addFlashAttribute("exito", "Entidad eliminada correctamente.");
        } catch (Exception e) {
            log.error("Falló la baja de la entidad {}: {}", id, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo eliminar la entidad: " + e.getMessage());
        }
        return "redirect:/admin/entidades";
    }

    // Administración de donaciones

    /** Dos vistas sobre la misma pantalla. Por defecto, todas las donaciones del sistema para actualizarlas,
     * cambiarles el estado o eliminarlas. */
    @GetMapping("/admin/donaciones")
    public String mostrarDonaciones(@RequestParam(name = "vista", required = false) String vista,
                                    @RequestParam(name = "q", required = false) String q,
                                    @RequestParam(name = "estado", required = false) String estado,
                                    @RequestParam(name = "page", defaultValue = "0") int page,
                                    @AuthenticationPrincipal OidcUser usuario,
                                    HttpServletRequest request,
                                    Model model) {
        agregarDatosDelAdmin(usuario, model);

        boolean matchmaking = "matchmaking".equalsIgnoreCase(vista);
        boolean vencidas = "vencidas".equalsIgnoreCase(vista);
        boolean pendientesVista = "pendientes".equalsIgnoreCase(vista);
        int paginaActual = normalizarPagina(page);
        model.addAttribute("vistaMatchmaking", matchmaking);
        model.addAttribute("vistaVencidas", vencidas);
        model.addAttribute("vistaPendientes", pendientesVista);
        model.addAttribute("q", q != null ? q : "");

        if (matchmaking) {
            PageResponse<ResultadoMatchmakingDTO> respuesta = donacionesClient
                    .obtenerResultadosMatchmakingPagina(paginaActual, TAMANO_PAGINA_ADMIN, q);
            PaginaAdmin<ResultadoMatchmakingDTO> paginaResultados = PaginaAdmin.from(respuesta,
                    paginaActual, TAMANO_PAGINA_ADMIN, "page", request);
            model.addAttribute("pagina", paginaResultados);
            model.addAttribute("resultados", paginaResultados.getContenido());
            model.addAttribute("pendientes", paginaResultados.getTotalElementos());
            model.addAttribute("estado", "");
        } else {
            String estadoEfectivo = (estado == null || estado.isBlank()) ? null : estado.trim().toUpperCase();
            if (estadoEfectivo == null) {
                if (vencidas) {
                    estadoEfectivo = "VENCIDO";
                } else if (pendientesVista) {
                    estadoEfectivo = "PENDIENTE_INGRESO";
                }
            }
            PageResponse<DonacionDTO> respuesta = donacionesClient.obtenerDonacionesPagina(
                    paginaActual, TAMANO_PAGINA_ADMIN, q, estadoEfectivo);
            PaginaAdmin<DonacionDTO> pagina = PaginaAdmin.from(respuesta, paginaActual,
                    TAMANO_PAGINA_ADMIN, "page", request);
            model.addAttribute("pagina", pagina);
            model.addAttribute("donaciones", pagina.getContenido());
            model.addAttribute("estado", estadoEfectivo != null ? estadoEfectivo : "");
            model.addAttribute("pendientes", totalDe(donacionesClient
                    .obtenerResultadosMatchmakingPagina(0, 1, null)));
            model.addAttribute("vencidas", 0L);
        }
        return "admin/donaciones";
    }

    /** Alta de donación. id a preseleccionar. Lo usa la vuelta desde el alta de donante: si el admin no
     * reconocía al donador, lo registra y vuelve acá con el nuevo ya elegido. */
    @GetMapping("/admin/donaciones/nuevo")
    public String nuevaDonacion(@RequestParam(name = "donante", required = false) UUID donante,
                                @AuthenticationPrincipal OidcUser usuario,
                                Model model) {
        agregarDatosDelAdmin(usuario, model);
        FormularioDonacionDTO formulario = new FormularioDonacionDTO();
        formulario.setIdDonante(donante);
        prepararFormularioDonacion(model, formulario);
        return "admin/donacion-nueva";
    }

    @PostMapping("/admin/donaciones/nuevo")
    public String registrarDonacion(@AuthenticationPrincipal OidcUser usuario,
                                    @ModelAttribute FormularioDonacionDTO formulario,
                                    Model model,
                                    RedirectAttributes redirect) {
        try {
            formulario.setOrigen(FormularioDonacionDTO.ORIGEN_ADMIN);
            formulario.validarYNormalizar();
            List<DonacionDTO> creadas = donacionesClient.registrarDonacion(formulario);
            redirect.addFlashAttribute("exito", mensajeDeAlta(creadas));
            return "redirect:/admin/donaciones";
        } catch (Exception e) {
            log.error("Falló el registro de una donación: {}", e.getMessage());
            agregarDatosDelAdmin(usuario, model);
            prepararFormularioDonacion(model, formulario);
            model.addAttribute("error", mensajeDeError(e, "No se pudo registrar la donación"));
            return "admin/donacion-nueva";
        }
    }

    /** Pantalla de actualización. Incluye el cambio de estado con su motivo, que viaja por otro endpoint (PATCH)
     * pero conceptualmente es parte de "actualizar la donación". */
    @GetMapping("/admin/donaciones/{id}/editar")
    public String editarDonacion(@PathVariable UUID id,
                                 @AuthenticationPrincipal OidcUser usuario,
                                 Model model,
                                 RedirectAttributes redirect) {
        DonacionDTO donacion = donacionesClient.obtenerDonacionPorId(id);
        if (donacion == null) {
            redirect.addFlashAttribute("error", "No encontramos la donación que querés editar.");
            return "redirect:/admin/donaciones";
        }

        agregarDatosDelAdmin(usuario, model);
        model.addAttribute("formulario", EdicionDonacionDTO.desde(donacion));
        model.addAttribute("donacion", donacion);
        prepararCatalogoDeBienes(model);
        return "admin/donacion-editar";
    }

    @PostMapping("/admin/donaciones/{id}/actualizar")
    public String actualizarDonacion(@PathVariable UUID id,
                                     @AuthenticationPrincipal OidcUser usuario,
                                     @ModelAttribute EdicionDonacionDTO formulario,
                                     Model model,
                                     RedirectAttributes redirect) {
        DonacionDTO donacion = donacionesClient.obtenerDonacionPorId(id);
        if (donacion == null) {
            redirect.addFlashAttribute("error", "No encontramos la donación que querés actualizar.");
            return "redirect:/admin/donaciones";
        }

        try {
            donacionesClient.actualizarDonacion(id, formulario.aPayload(donacion.puedeEditarBienes()));
            redirect.addFlashAttribute("exito", "Donación actualizada correctamente.");
            return "redirect:/admin/donaciones";
        } catch (Exception e) {
            log.error("Falló la actualización de la donación {}: {}", id, e.getMessage());
            agregarDatosDelAdmin(usuario, model);
            model.addAttribute("formulario", formulario);
            model.addAttribute("donacion", donacion);
            prepararCatalogoDeBienes(model);
            model.addAttribute("error", mensajeDeError(e, "No se pudo actualizar la donación"));
            return "admin/donacion-editar";
        }
    }

    /** Cambio de estado con justificación. */
    @PostMapping("/admin/donaciones/{id}/estado")
    public String cambiarEstadoDonacion(@PathVariable UUID id,
                                        @RequestParam(name = "nuevoEstado", required = false) String nuevoEstado,
                                        @RequestParam(name = "justificacion", required = false) String justificacion,
                                        RedirectAttributes redirect) {
        String motivo = justificacion == null ? "" : justificacion.trim();
        try {
            if (nuevoEstado == null || nuevoEstado.isBlank()) {
                throw new IllegalArgumentException("Elegí a qué estado querés pasar la donación.");
            }
            if (motivo.isEmpty()) {
                throw new IllegalArgumentException("Escribí el motivo del cambio de estado.");
            }
            donacionesClient.cambiarEstadoDonacion(id, nuevoEstado.trim().toUpperCase(), motivo);
            redirect.addFlashAttribute("exito",
                    "Estado actualizado a " + DonacionDTO.etiquetaDeEstado(nuevoEstado) + ".");
            return "redirect:/admin/donaciones";
        } catch (Exception e) {
            log.error("Falló el cambio de estado de la donación {} a {}: {}", id, nuevoEstado, e.getMessage());
            redirect.addFlashAttribute("error", mensajeDeError(e, "No se pudo cambiar el estado"));
            return "redirect:/admin/donaciones/" + id + "/editar";
        }
    }

    @PostMapping("/admin/donaciones/{id}/eliminar")
    public String eliminarDonacion(@PathVariable UUID id, RedirectAttributes redirect) {
        try {
            donacionesClient.eliminarDonacion(id);
            redirect.addFlashAttribute("exito", "Donación eliminada correctamente.");
        } catch (Exception e) {
            log.error("Falló la baja de la donación {}: {}", id, e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo eliminar la donación: " + e.getMessage());
        }
        return "redirect:/admin/donaciones";
    }

    /** Dispara el asignador sobre todas las donaciones en depósito. */
    @PostMapping("/admin/donaciones/matchmaking/ejecutar")
    public String ejecutarMatchmaking(RedirectAttributes redirect) {
        try {
            donacionesClient.ejecutarMatchmaking();
            log.info("Matchmaking ejecutado desde el panel admin");
            redirect.addFlashAttribute("exito",
                    "Asignador ejecutado. Abajo quedan las donaciones que consiguieron propuestas; "
                            + "las que no aparecen siguen en depósito porque ninguna entidad tiene "
                            + "una necesidad compatible.");
        } catch (Exception e) {
            log.error("Falló la ejecución del asignador: {}", e.getMessage());
            redirect.addFlashAttribute("error", "No se pudo ejecutar el asignador: " + e.getMessage());
        }
        return "redirect:/admin/donaciones?vista=matchmaking";
    }

    /** Aprueba una propuesta del ranking: la donación queda asignada a esa entidad, se suma a su necesidad y
     * sale publicada a logística. posición 1-based de la propuesta elegida. */
    @PostMapping("/admin/donaciones/{id}/asignar")
    public String asignarDonacion(@PathVariable UUID id,
                                  @RequestParam(name = "posicion", required = false) Integer posicion,
                                  @RequestParam(name = "entidad", required = false) String entidad,
                                  RedirectAttributes redirect) {
        try {
            if (posicion == null || posicion < 1) {
                throw new IllegalArgumentException("Elegí una de las entidades propuestas.");
            }
            donacionesClient.asignarPropuesta(id, posicion);
            redirect.addFlashAttribute("exito", entidad == null || entidad.isBlank()
                    ? "Donación asignada correctamente."
                    : "Donación asignada a " + entidad + ". Ya quedó lista para entregar.");
        } catch (Exception e) {
            log.error("Falló la asignación de la donación {} (propuesta {}): {}", id, posicion, e.getMessage());
            // El backend sí manda cuerpo cuando algo sale mal, así que se muestra. Se agrega la
            // causa habitual porque el mensaje suele ser genérico ("Error interno del servidor").
            redirect.addFlashAttribute("error", mensajeDeError(e,
                    "No se pudo asignar la donación. Puede que la propuesta haya quedado vieja "
                            + "(volvé a ejecutar el asignador) o que la necesidad ya esté satisfecha"));
        }
        return "redirect:/admin/donaciones?vista=matchmaking";
    }

    /** Atributos del formulario de alta de donación: el comando y la lista de donantes entre los que elegir. Se
     * mandan todos y el filtrado es en el navegador, igual que en /admin/donantes. */
    private void prepararFormularioDonacion(Model model, FormularioDonacionDTO formulario) {
        if (formulario.getBienes() == null || formulario.getBienes().isEmpty()) {
            formulario.setBienes(new ArrayList<>(List.of(new BienDonacionDTO())));
        }
        model.addAttribute("formulario", formulario);
        model.addAttribute("donantes", donacionesClient.obtenerDonantes());
        prepararCatalogoDeBienes(model);
    }

    /** Catálogo de categorías y subcategorías para los selects de bienes. */
    private void prepararCatalogoDeBienes(Model model) {
        Map<String, List<String>> catalogo = donacionesClient.obtenerCatalogoCategorias();
        if (catalogo == null) {
            catalogo = Map.of();
        }
        model.addAttribute("catalogo", catalogo);
        // Lista plana de subcategorías: el select de subcategoría se renderiza con todas para que
        // th:field pueda marcar como selected la que ya tenía el bien (una opción que no está en
        // el DOM no se puede seleccionar). El filtrado por categoría lo hace el JS en el navegador.
        model.addAttribute("subcategorias", catalogo.values().stream()
                .flatMap(List::stream)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList());
    }

    /** Avisa cuándo el formulario se partió en varias donaciones, para que no sorprenda. */
    private static String mensajeDeAlta(List<DonacionDTO> creadas) {
        String base = creadas.size() > 1
                ? "Donación registrada: quedó segmentada en " + creadas.size()
                        + " donaciones, una por subcategoría y unidad de medida."
                : "Donación registrada correctamente.";
        return base + " Queda en depósito: ejecutá el asignador desde la vista de matchmaking "
                + "para proponerle entidades.";
    }

    /** Atributos comunes del formulario de donante: el comando y las filas repetibles ya cargadas. */
    private void prepararFormulario(Model model,
                                    FormularioDonanteDTO formulario,
                                    List<MediosContactoDTO> medios,
                                    List<RepresentanteDTO> representantes) {
        model.addAttribute("formulario", formulario);
        model.addAttribute("mediosPrecargados", medios != null ? medios : List.of());
        model.addAttribute("representantesPrecargados", representantes != null ? representantes : List.of());
    }

    /** Los errores de validación propios se muestran tal cual; los del backend, resumidos. */
    private static String mensajeDeError(Exception e, String prefijo) {
        if (e instanceof IllegalArgumentException) {
            return e.getMessage();
        }
        if (e instanceof org.springframework.web.client.RestClientResponseException respuesta) {
            java.util.Optional<String> mensaje = ar.edu.utn.frba.ddsi.front.clients.MensajeDelBackend.de(respuesta);
            if (mensaje.isPresent()) {
                return mensaje.get();
            }
        }
        return prefijo + ": " + e.getMessage();
    }

    /** Datos que consume la cabecera de admin (nombre, apellido y rol). */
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
    private static final int TAMANO_PAGINA_ADMIN = 10;

    private static int normalizarPagina(int page) {
        return Math.max(0, page);
    }

    private static Boolean parseBooleano(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        if ("true".equalsIgnoreCase(valor) || "1".equals(valor)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(valor) || "0".equals(valor)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private static long totalDe(PageResponse<?> respuesta) {
        return respuesta == null ? 0L : respuesta.getTotalElements();
    }

}
