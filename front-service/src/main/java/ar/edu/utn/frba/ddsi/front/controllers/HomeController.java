package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.clients.IncentivosClient;
import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.clients.NotificacionesServicioClient;
import ar.edu.utn.frba.ddsi.front.config.PoliticaDeReclamo;
import ar.edu.utn.frba.ddsi.front.dto.DireccionDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDestacadaDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDestacadaMapaDTO;
import ar.edu.utn.frba.ddsi.front.utils.ImagenesDonacion;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.IdentidadDTO;
import ar.edu.utn.frba.ddsi.front.services.VerificacionEmailService;
import ar.edu.utn.frba.ddsi.front.terminos.RolTerminos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;


import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Controller
public class HomeController {

    private static final Logger log = LoggerFactory.getLogger(HomeController.class);

    private static final String CONFLICTO_DE_PERFIL =
            "Ese perfil ya está vinculado a otra cuenta. Iniciá sesión con la cuenta original "
                    + "o contactá a un administrador.";

    private final DonacionesClient donacionesClient;
    private final IncentivosClient incentivosClient;
    private final KeycloakRegistrationClient keycloakRegistrationClient;
    private final PoliticaDeReclamo politicaDeReclamo;
    private final VerificacionEmailService verificacionEmailService;

    /** Opcional para no romper los constructores de tests. */
    @Autowired(required = false)
    private NotificacionesServicioClient notificacionesServicioClient;

    @Autowired
    public HomeController(DonacionesClient donacionesClient,
                          IncentivosClient incentivosClient,
                          KeycloakRegistrationClient keycloakRegistrationClient,
                          PoliticaDeReclamo politicaDeReclamo,
                          VerificacionEmailService verificacionEmailService) {
        this.donacionesClient = donacionesClient;
        this.incentivosClient = incentivosClient;
        this.keycloakRegistrationClient = keycloakRegistrationClient;
        this.politicaDeReclamo = politicaDeReclamo;
        this.verificacionEmailService = verificacionEmailService;
    }

    /** Compatibilidad con los stubs de tests (sin landing de destacadas). */
    public HomeController(DonacionesClient donacionesClient,
                          KeycloakRegistrationClient keycloakRegistrationClient,
                          PoliticaDeReclamo politicaDeReclamo) {
        this(donacionesClient, null, keycloakRegistrationClient, politicaDeReclamo, null);
    }

    /** Compatibilidad con los stubs de tests (verificación de email desactivada). */
    public HomeController(DonacionesClient donacionesClient, KeycloakRegistrationClient keycloakRegistrationClient) {
        this(donacionesClient, null, keycloakRegistrationClient, new PoliticaDeReclamo(false), null);
    }

    @GetMapping("/login")
    public String login(@RequestParam(value = "error", required = false) String error,
                        @RequestParam(value = "logout", required = false) String logout,
                        Model model) {
        return "redirect:/oauth2/authorization/keycloak";
    }

    @GetMapping("/register")
    public String register() {
        return "register";
    }

    /** Compatibilidad con tests y llamadas internas sin autenticación. */
    public String register(Map<String, String> form, Model model) {
        return register(form, model, null);
    }

    @PostMapping("/register")
    public String register(@RequestParam Map<String, String> form, Model model,
                           Authentication authentication) {
        String userId = null;
        Map<String, String> datosFormulario = new LinkedHashMap<>(form);
        datosFormulario.remove("password");
        model.addAttribute("formularioRegistro", datosFormulario);
        try {
            String username = form.get("username");
            String password = form.get("password");
            String email = normalizarEmail(form.get("email"));
            if (username == null || username.trim().length() < 3 || password == null || password.length() < 8) {
                throw new IllegalArgumentException("Ingresá un usuario de al menos 3 caracteres y una contraseña de al menos 8 caracteres.");
            }
            username = username.trim();
            if (email == null) {
                throw new IllegalArgumentException("Ingresá un correo electrónico válido (por ejemplo, nombre@dominio.com).");
            }
            if (!"true".equalsIgnoreCase(form.get("aceptaTerminos"))) {
                throw new IllegalArgumentException("Tenés que aceptar los términos y condiciones para crear tu cuenta.");
            }

            // 1) Pre-chequeo contra Keycloak: si ya existe la cuenta, no creamos nada y derivamos
            //    a "iniciá sesión y agregá el rol" desde la cuenta existente.
            String role = rolParaTipoRegistro(form.get("tipoRegistro"), authentication);
            if (keycloakRegistrationClient.existeUsuarioConEmail(email)) {
                log.info("Registro: el email ya tiene cuenta email={}", email);
                model.addAttribute("aviso", "Ya existe una cuenta con ese correo. Iniciá sesión y agregá el rol "
                        + etiquetaRole(role) + " desde tu cuenta.");
                return "register";
            }
            if (keycloakRegistrationClient.existeUsuarioConUsername(username)) {
                log.info("Registro: el usuario ya existe username={}", username);
                model.addAttribute("aviso", "Ese nombre de usuario ya está en uso. Elegí otro o iniciá sesión.");
                return "register";
            }
            // Una cuenta recién creada tiene el mail verificado solo si la verificación está apagada.
            boolean emailVerificado = !politicaDeReclamo.isVerificacionHabilitada();

            // El mail pudo haber pertenecido a una cuenta dada de baja: sus notificaciones
            // viejas quedan anonimizadas para que la cuenta nueva arranque con la bandeja limpia.
            // Se hace ANTES de crear el perfil (la bienvenida nueva se envía después).
            if (notificacionesServicioClient != null) {
                notificacionesServicioClient.anonimizarDirecciones(List.of(email));
            }

            // 2) Cuenta en Keycloak (si falla acá no se crea ningún perfil).
            String[] nombreApellido = nombreApellidoPara(form, username);
            try {
                userId = keycloakRegistrationClient.crearUsuario(username, password, email, role,
                        nombreApellido[0], nombreApellido[1]);
            } catch (RestClientResponseException e) {
                log.warn("Keycloak rechazó la creación de la cuenta: {}", e.getStatusCode());
                model.addAttribute(e.getStatusCode().value() == 409 ? "aviso" : "error",
                        e.getStatusCode().value() == 409
                                ? "Ya existe una cuenta con ese correo o usuario. Iniciá sesión y agregá el rol desde tu cuenta."
                                : "No pudimos crear tu cuenta. Intentá nuevamente más tarde.");
                return "register";
            } catch (Exception e) {
                // La cuenta pudo haberse creado igual: si Keycloak responde tarde, se corta la
                // conexión o se pierde la respuesta, userId queda en null aunque el usuario exista.
                // Se busca por email/username y, si está, se continúa con el alta del perfil.
                userId = buscarCuentaExistente(email, username);
                if (userId == null) {
                    log.error("No se pudo crear la cuenta en Keycloak: {}", e.getMessage(), e);
                    model.addAttribute("error",
                            "No se pudo conectar con los servicios de registro. Intentá nuevamente más tarde.");
                    return "register";
                }
                log.warn("La creación devolvió error pero la cuenta ya existe; se continúa con userId={}: {}",
                        userId, e.getMessage());
            }

            // 3) Perfil de dominio. Si el email ya tiene un perfil del mismo rol, se reutiliza en
            //    lugar de duplicarlo; si no, se crea uno nuevo.
            boolean perfilNuevo = false;
            try {
                IdentidadDTO identidadPrevia = donacionesClient.buscarIdentidadPorEmail(email);
                java.util.UUID perfilId = perfilPorRol(identidadPrevia, role);
                if (perfilId == null) {
                    Map<String, String> datos = new LinkedHashMap<>(form);
                    datos.put("email", email);
                    datos.put("username", username);
                    // La bienvenida la manda el front al finalizar todo el registro.
                    datos.put("notificarRegistro", "false");
                    if (userId != null) {
                        datos.put("keycloakSub", userId);
                    }
                    try {
                        perfilId = donacionesClient.registrarUsuario(form.get("tipoRegistro"), datos, userId);
                        perfilNuevo = true;
                    } catch (Exception altaError) {
                        // El perfil pudo quedar creado aunque la respuesta se haya perdido
                        // (por ejemplo, timeout mientras el backend geocodificaba la dirección).
                        java.util.UUID recuperado = perfilExistentePorEmail(email, role);
                        if (recuperado == null) {
                            throw altaError;
                        }
                        log.warn("El alta del perfil devolvió error pero el perfil ya existe ({}); se continúa",
                                altaError.getMessage());
                        perfilId = recuperado;
                        perfilNuevo = true;
                    }
                } else if (identidadPrevia.isVinculada()) {
                    // El perfil ya está reclamado por otra cuenta: no se puede apropiar.
                    eliminarCuentaSiCorresponde(userId);
                    model.addAttribute("error", CONFLICTO_DE_PERFIL);
                    return "register";
                } else if (userId != null && politicaDeReclamo.puedeReclamar(false, emailVerificado)) {
                    // Perfil huérfano y mail verificado: lo vinculamos con esta cuenta de Keycloak.
                    try {
                        donacionesClient.vincularIdentidad(userId, role, perfilId);
                    } catch (Exception mappingError) {
                        eliminarCuentaSiCorresponde(userId);
                        log.warn("No se pudo vincular el perfil existente de {} ({}): {}", username, role, mappingError.getMessage());
                        model.addAttribute("error", CONFLICTO_DE_PERFIL);
                        return "register";
                    }
                }
                // Si el mail todavía no está verificado, el perfil importado queda sin vincular:
                // se vincula solo cuando la persona verifica el mail e inicia sesión (IdentidadService).
            } catch (IllegalArgumentException e) {
                eliminarCuentaSiCorresponde(userId);
                model.addAttribute("error", e.getMessage());
                return "register";
            } catch (RestClientResponseException e) {
                eliminarCuentaSiCorresponde(userId);
                log.warn("Donaciones rechazó el alta con estado {}", e.getStatusCode());
                model.addAttribute("error", mensajeErrorPerfil(e));
                return "register";
            } catch (Exception e) {
                eliminarCuentaSiCorresponde(userId);
                log.error("Error al crear el perfil en Donaciones", e);
                model.addAttribute("error", "No pudimos guardar tu perfil. Intentá nuevamente más tarde.");
                return "register";
            }

            // 4) Sincronizar roles: el solicitado + los que ya estén vinculados al email.
            try {
                Set<String> roles = new LinkedHashSet<>();
                roles.add(role);
                ar.edu.utn.frba.ddsi.front.dto.IdentidadDTO identidad = userId != null
                        ? donacionesClient.buscarIdentidadPorSub(userId) : null;
                if (identidad == null) {
                    // El fallback por email solo puede traer un perfil huérfano:
                    // nunca se heredan roles de un perfil ya reclamado por otra cuenta.
                    IdentidadDTO porEmail = donacionesClient.buscarIdentidadPorEmail(email);
                    if (porEmail != null && politicaDeReclamo.puedeReclamar(porEmail.isVinculada(), emailVerificado)) {
                        identidad = porEmail;
                    }
                }
                if (identidad != null) {
                    if (identidad.getRoles() != null) {
                        roles.addAll(identidad.getRoles());
                    }
                    if (userId != null) {
                        if (identidad.getEntidadId() != null) {
                            vincularSilencioso(userId, "ENTIDAD", identidad.getEntidadId(), username);
                        }
                        if (identidad.getDonanteId() != null) {
                            vincularSilencioso(userId, "DONANTE", identidad.getDonanteId(), username);
                        }
                        if (identidad.getAdminId() != null) {
                            vincularSilencioso(userId, "ADMIN", identidad.getAdminId(), username);
                        }
                    }
                }
                roles.addAll(keycloakRegistrationClient.rolesDeUsuariosConEmail(email));
                keycloakRegistrationClient.asignarRoles(userId, roles);
            } catch (Exception roleError) {
                // El alta ya quedó hecha: una falla al sincronizar roles no debe tumbar el registro.
                log.warn("No se pudieron sincronizar los roles de {} con el email {}: {}", username, email, roleError.getMessage());
            }
            registrarAceptacionInicial(userId, role);
            log.info("Cuenta registrada usuario={} rol={} email={}", username, role, email);
            boolean verificacionActiva = politicaDeReclamo.isVerificacionHabilitada()
                    && verificacionEmailService != null;
            // La bienvenida sale recién cuando la cuenta está usable: si hay verificación por
            // mail, se envía al verificar (para que el primer mail sea el de verificación y no
            // un saludo corto que parece vacío). Sin verificación, sale ahora.
            if (!verificacionActiva && perfilNuevo && "DONANTE".equals(role)
                    && notificacionesServicioClient != null) {
                boolean bienvenida = notificacionesServicioClient.enviarEmail(email,
                        "Nuevo Registro en DonaTrack", "Gracias por registrarte en DonaTrack.");
                if (!bienvenida) {
                    log.warn("No se pudo enviar la bienvenida a {}", email);
                }
            }
            if (verificacionActiva) {
                boolean enviado = verificacionEmailService.enviar(userId, email);
                model.addAttribute("msg", enviado
                        ? "Tu cuenta quedó creada. Te enviamos un correo a " + email
                          + " para verificarla: abrí el link antes de ingresar."
                        : "Tu cuenta quedó creada, pero no pudimos enviarte el correo de verificación. "
                          + "Intentá ingresar más tarde.");
            } else {
                model.addAttribute("msg", "Tu cuenta quedó creada. Ya podés ingresar con tu usuario y contraseña.");
            }
        } catch (IllegalArgumentException e) {
            eliminarCuentaSiCorresponde(userId);
            model.addAttribute("error", e.getMessage());
        } catch (ResourceAccessException e) {
            eliminarCuentaSiCorresponde(userId);
            log.error("No se pudo conectar con Keycloak o Donaciones durante el registro: {}", e.getMessage());
            model.addAttribute("error", "No se pudo conectar con los servicios de registro. Intentá nuevamente más tarde.");
        } catch (Exception e) {
            eliminarCuentaSiCorresponde(userId);
            log.error("Error al crear cuenta en Keycloak o perfil en Donaciones", e);
            model.addAttribute("error", "No se pudo crear la cuenta. Intentá nuevamente más tarde.");
        }
        return "register";
    }

    /** El checkbox del registro ya es una aceptación: se guarda la versión del rol para no volver a pedirla en
     * el primer ingreso. Si falla, la pantalla de aceptación la vuelve a pedir; no se corta el alta. */
    private void registrarAceptacionInicial(String userId, String role) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        RolTerminos.desdeRol(role).ifPresent(rol -> {
            try {
                keycloakRegistrationClient.marcarTerminosAceptados(userId, rol);
            } catch (RuntimeException e) {
                log.warn("No se pudo registrar la aceptación de términos de {} para {}; se pedirá en el "
                        + "primer ingreso: {}", userId, rol, e.getMessage());
            }
        });
    }

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private static String normalizarEmail(String email) {
        if (email == null) {
            return null;
        }
        String normalizado = email.trim().toLowerCase();
        return EMAIL_PATTERN.matcher(normalizado).matches() ? normalizado : null;
    }

    private static String mensajeErrorPerfil(RestClientResponseException exception) {
        if (exception.getStatusCode().value() == 409) {
            return "Ya existe un perfil con esos datos. Revisá el documento o CUIT e intentá nuevamente.";
        }
        if (exception.getStatusCode().is4xxClientError()) {
            return ar.edu.utn.frba.ddsi.front.clients.MensajeDelBackend.de(exception).orElse( "El servicio de perfiles rechazó los datos. Revisá los campos del formulario e intentá nuevamente.");
        }
        return "No se pudo guardar el perfil de donante. Intentá nuevamente más tarde.";
    }

    private static String rolParaTipoRegistro(String tipoRegistro, Authentication authentication) {
        if (tipoRegistro == null) {
            throw new IllegalArgumentException("Seleccioná un tipo de registro válido.");
        }
        return switch (tipoRegistro) {
            case "DONANTE" -> "DONANTE";
            case "ENTIDAD" -> "ENTIDAD";
            case "ADMIN" -> {
                if (!esAdmin(authentication)) {
                    throw new IllegalArgumentException(
                            "Solo un administrador puede crear otro administrador.");
                }
                yield "ADMIN";
            }
            default -> throw new IllegalArgumentException("Seleccioná un tipo de registro válido.");
        };
    }

    private static boolean esAdmin(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }

    /** Nombre y apellido visibles para Keycloak (el perfil declarativo los exige). */
    private static String[] nombreApellidoPara(Map<String, String> form, String username) {
        String nombre = blankToNull(form.get("nombre"));
        String apellido = blankToNull(form.get("apellido"));
        String razonSocial = blankToNull(form.get("razonSocial"));
        String nombreAMostrar = blankToNull(form.get("nombreAMostrar"));
        if (nombre != null) {
            return new String[]{nombre, apellido != null ? apellido : nombre};
        }
        if (razonSocial != null) {
            return new String[]{razonSocial, razonSocial};
        }
        if (nombreAMostrar != null) {
            return new String[]{nombreAMostrar, nombreAMostrar};
        }
        return new String[]{username, username};
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Perfil de dominio ya vinculado al email para el rol indicado, o null si no existe. */
    private static java.util.UUID perfilPorRol(IdentidadDTO identidad, String rol) {
        if (identidad == null || rol == null) {
            return null;
        }
        return switch (rol) {
            case "DONANTE" -> identidad.getDonanteId();
            case "ENTIDAD" -> identidad.getEntidadId();
            case "ADMIN" -> identidad.getAdminId();
            default -> null;
        };
    }

    private static String etiquetaRole(String rol) {
        return switch (rol) {
            case "DONANTE" -> "Donante";
            case "ENTIDAD" -> "Entidad beneficiaria";
            case "ADMIN" -> "Administración";
            default -> rol;
        };
    }

    /** Vincula el perfil con la cuenta de Keycloak sin romper el alta si falla. */
    private void vincularSilencioso(String userId, String rol, java.util.UUID perfilId, String username) {
        try {
            donacionesClient.vincularIdentidad(userId, rol, perfilId);
        } catch (Exception e) {
            log.warn("No se pudo vincular el perfil de {} ({}): {}", username, rol, e.getMessage());
        }
    }

    private void eliminarCuentaSiCorresponde(String userId) {
        if (userId == null) {
            return;
        }
        try {
            keycloakRegistrationClient.eliminarUsuario(userId);
        } catch (Exception e) {
            log.error("No se pudo revertir el alta de la cuenta de Keycloak {}", userId, e);
        }
    }

    /** Perfil del rol ya creado para ese email, o null. No propaga fallas del backend. */
    private java.util.UUID perfilExistentePorEmail(String email, String role) {
        try {
            return perfilPorRol(donacionesClient.buscarIdentidadPorEmail(email), role);
        } catch (Exception e) {
            log.warn("No se pudo verificar si el perfil ya existía para {}: {}", email, e.getMessage());
            return null;
        }
    }

    /** Busca la cuenta por email o username sin propagar fallas de Keycloak. */
    private String buscarCuentaExistente(String email, String username) {
        try {
            String porEmail = keycloakRegistrationClient.buscarUsuarioIdPorEmail(email);
            return porEmail != null ? porEmail : keycloakRegistrationClient.buscarUsuarioIdPorUsername(username);
        } catch (Exception e) {
            log.warn("No se pudo verificar si la cuenta ya existía: {}", e.getMessage());
            return null;
        }
    }

    /** Términos y condiciones y política de privacidad. Página pública. */
    @GetMapping("/terminos")
    public String terminos() {
        return "terminos";
    }

    /** Landing pública: si incentivos no responde, la lista de destacadas queda vacía y el landing se sigue
     * mostrando. */
    @GetMapping({"/", "/landing"})
    public String landing(Authentication authentication, Model model) {
        boolean esDonante = authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_DONANTE"))
                && !esAdmin(authentication);
        List<DonacionDestacadaDTO> destacadas = incentivosClient != null
                ? incentivosClient.obtenerDonacionesDestacadas()
                : Collections.emptyList();
        List<DonacionDTO> donaciones = donacionesClient.obtenerTodasLasDonaciones();
        if (donaciones == null) {
            donaciones = Collections.emptyList();
        }
        Map<UUID, DonacionDTO> donacionesPorId = donaciones.stream()
                .filter(donacion -> donacion.getId() != null)
                .collect(Collectors.toMap(DonacionDTO::getId, donacion -> donacion, (a, b) -> a));
        List<DonacionDTO> galeriaEntregas = crearGaleriaEntregas(destacadas, donaciones);
        model.addAttribute("esDonante", esDonante);
        model.addAttribute("destacadas", destacadas);
        model.addAttribute("galeriaEntregas", galeriaEntregas);
        List<EntidadBeneficiariaDTO> entidades = donacionesClient.obtenerEntidades();
        model.addAttribute("destacadasMapa",
                enriquecerDestacadasConUbicacion(destacadas, entidades, donacionesPorId));
        model.addAttribute("entregadasMapa",
                enriquecerEntregadasConUbicacion(destacadas, donaciones, entidades));
        model.addAttribute("entidades", entidades);
        return "landing";
    }

    private List<DonacionDTO> crearGaleriaEntregas(
            List<DonacionDestacadaDTO> destacadas,
            List<DonacionDTO> donaciones) {
        Map<UUID, DonacionDTO> entregasConFoto = new LinkedHashMap<>();
        if (donaciones != null) {
            donaciones.stream()
                    .filter(this::esEntregaConFoto)
                    .forEach(donacion -> entregasConFoto.put(donacion.getId(), donacion));
        }

        if (destacadas != null) {
            destacadas.stream()
                    .filter(destacada -> destacada.idDonacion() != null)
                    .filter(destacada -> !entregasConFoto.containsKey(destacada.idDonacion()))
                    .map(destacada -> donacionesClient.obtenerDonacionPorId(destacada.idDonacion()))
                    .filter(this::esEntregaConFoto)
                    .forEach(donacion -> entregasConFoto.put(donacion.getId(), donacion));
        }

        return entregasConFoto.values().stream()
                .sorted(Comparator.comparing(
                        DonacionDTO::getFechaEntrega,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private boolean esEntregaConFoto(DonacionDTO donacion) {
        return donacion != null
                && donacion.getId() != null
                && "ENTREGADO".equalsIgnoreCase(donacion.getEstado())
                && donacion.imagenPrincipal() != null;
    }

    private List<DonacionDestacadaMapaDTO> enriquecerDestacadasConUbicacion(
            List<DonacionDestacadaDTO> destacadas,
            List<EntidadBeneficiariaDTO> entidades,
            Map<UUID, DonacionDTO> donacionesPorId) {
        Map<UUID, EntidadBeneficiariaDTO> entidadesPorId = indexarEntidades(entidades);

        // Incentivos selecciona por misión completada, pero el estado canónico es el de
        // donaciones-service. Sólo publicamos como destacada una donación que ya está
        // entregada; una completada que sigue en viaje no debe aparecer en el landing.
        return destacadas.stream()
                .map(destacada -> donacionCompleta(destacada.idDonacion(), donacionesPorId))
                .filter(Objects::nonNull)
                .filter(donacion -> "ENTREGADO".equalsIgnoreCase(donacion.getEstado()))
                .map(donacion -> crearDonacionMapa(donacion, entidadesPorId))
                .toList();
    }

    private DonacionDTO donacionCompleta(
            UUID idDonacion,
            Map<UUID, DonacionDTO> donacionesPorId) {
        if (idDonacion == null) {
            return null;
        }
        DonacionDTO detalle = donacionesClient.obtenerDonacionPorId(idDonacion);
        return detalle != null ? detalle : donacionesPorId.get(idDonacion);
    }

    private List<DonacionDestacadaMapaDTO> enriquecerEntregadasConUbicacion(
            List<DonacionDestacadaDTO> destacadas,
            List<DonacionDTO> donaciones,
            List<EntidadBeneficiariaDTO> entidades) {
        Set<String> idsDestacados = destacadas.stream()
                .filter(donacion -> donacion.idDonacion() != null)
                .map(donacion -> donacion.idDonacion().toString())
                .collect(Collectors.toSet());
        Map<UUID, EntidadBeneficiariaDTO> entidadesPorId = indexarEntidades(entidades);

        return donaciones.stream()
                .filter(donacion -> "ENTREGADO".equalsIgnoreCase(donacion.getEstado()))
                .filter(donacion -> donacion.getId() != null
                        && !idsDestacados.contains(donacion.getId().toString()))
                .map(donacion -> crearDonacionMapa(donacion, entidadesPorId))
                .toList();
    }

    private Map<UUID, EntidadBeneficiariaDTO> indexarEntidades(List<EntidadBeneficiariaDTO> entidades) {
        return entidades.stream()
                .filter(entidad -> entidad.getId() != null)
                .collect(Collectors.toMap(
                        EntidadBeneficiariaDTO::getId,
                        Function.identity(),
                        (primera, ignorada) -> primera,
                        LinkedHashMap::new));
    }

    private DonacionDestacadaMapaDTO crearDonacionMapa(
            DonacionDTO donacion,
            Map<UUID, EntidadBeneficiariaDTO> entidadesPorId) {
        EntidadBeneficiariaDTO entidad = donacion.getIdEntidad() == null
                ? null
                : entidadesPorId.get(donacion.getIdEntidad());
        DireccionDTO direccion = entidad != null ? entidad.getDireccion() : null;
        return new DonacionDestacadaMapaDTO(
                donacion.getId(),
                donacion.getFechaEntrega() != null
                        ? donacion.getFechaEntrega().atStartOfDay() : null,
                donacion.getCantidadTotalBienes(),
                donacion.getCategoriaBienName(),
                donacion.getSubcategoriaName(),
                donacion.getEntidadBeneficiaria(),
                donacion.getEstado(),
                direccion != null ? direccion.getLatitud() : null,
                direccion != null ? direccion.getLongitud() : null,
                direccion != null ? nombreUbicacion(direccion) : null,
                donacion.imagenPrincipal(),
                ImagenesDonacion.imagenRespaldo(donacion.getId()));
    }

    private String nombreUbicacion(DireccionDTO direccion) {
        if (direccion.getCiudad() != null && !direccion.getCiudad().isBlank()) {
            return direccion.getCiudad();
        }
        return direccion.getProvincia() != null && !direccion.getProvincia().isBlank()
                ? direccion.getProvincia()
                : direccion.getPais();
    }

    @GetMapping("/panel")
    public String panel() {
        return "redirect:/admin";
    }
}
