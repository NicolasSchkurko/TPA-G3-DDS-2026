package ar.edu.utn.frba.ddsi.front.clients;

import ar.edu.utn.frba.ddsi.front.dto.AdminDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.FormularioDonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.IdentidadDTO;
import ar.edu.utn.frba.ddsi.front.dto.NecesidadDTO;
import ar.edu.utn.frba.ddsi.front.dto.PageResponse;
import ar.edu.utn.frba.ddsi.front.dto.PersonaDonanteDTO;
import ar.edu.utn.frba.ddsi.front.dto.ResultadoMatchmakingDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class DonacionesClient {

    private static final Logger log = LoggerFactory.getLogger(DonacionesClient.class);

    /** Token compartido con donaciones-service para los endpoints internos de identidad. */
    @Value("${INTERNAL_TOKEN:}")
    private String internalToken;

    private final RestClient restClient;

    private final DonacionesGrpcClient donacionesGrpcClient;

    private final String baseUrl;

    @Autowired
    public DonacionesClient(RestClient restClient,
                            @Lazy DonacionesGrpcClient donacionesGrpcClient,
                            @Value("${servicio.donaciones.url}") String baseUrl) {
        this.restClient = restClient;
        this.donacionesGrpcClient = donacionesGrpcClient;
        this.baseUrl = baseUrl;
    }

    /** Catálogo compartido de categorías y subcategorías de bienes. */
    public Map<String, List<String>> obtenerCatalogoCategorias() {
        try {
            Map<String, List<String>> catalogo = restClient.get()
                    .uri(baseUrl + "/api/categorias")
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, List<String>>>() {});
            return catalogo != null ? catalogo : Map.of();
        } catch (Exception e) {
            log.warn("No se pudo obtener el catálogo de categorías desde {}: {}", baseUrl, e.getMessage());
            return Map.of();
        }
    }

    public List<DonacionDTO> obtenerTodasLasDonaciones() {
        try {
            int pageSize = 100;
            PageResponse<DonacionDTO> page = restClient.get()
                    .uri(baseUrl + "/api/donaciones?page=0&size={size}", pageSize)
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<DonacionDTO>>() {});
            if (page == null || page.getContent() == null) {
                return Collections.emptyList();
            }

            List<DonacionDTO> donaciones = new ArrayList<>(page.getContent());
            for (int pageNumber = 1; pageNumber < page.getTotalPages(); pageNumber++) {
                PageResponse<DonacionDTO> nextPage = restClient.get()
                        .uri(baseUrl + "/api/donaciones?page={page}&size={size}", pageNumber, pageSize)
                        .retrieve()
                        .body(new ParameterizedTypeReference<PageResponse<DonacionDTO>>() {});
                if (nextPage != null && nextPage.getContent() != null) {
                    donaciones.addAll(nextPage.getContent());
                }
            }
            return donaciones;
        } catch (Exception e) {
            log.error("Error al obtener donaciones desde {}: {}", baseUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

    /** Página del listado administrativo: búsqueda, estado y pendientes de ingreso primero. */
    public PageResponse<DonacionDTO> obtenerDonacionesPagina(int page, int size, String q, String estado) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/api/donaciones")
                    .queryParam("page", page)
                    .queryParam("size", size)
                    .queryParam("priorizarPendientes", true);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            if (estado != null && !estado.isBlank()) {
                builder.queryParam("estado", estado.trim());
            }
            PageResponse<DonacionDTO> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<DonacionDTO>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener donaciones paginadas desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** Página de donantes activos con búsqueda y filtro por tipo de persona. */
    public PageResponse<PersonaDonanteDTO> obtenerDonantesPagina(int page, int size, String q, String tipo) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/api/personas")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            if (tipo != null && !tipo.isBlank()) {
                builder.queryParam("tipo", tipo.trim());
            }
            PageResponse<PersonaDonanteDTO> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<PersonaDonanteDTO>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener donantes paginados desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** Página de resultados de matchmaking con búsqueda. */
    public PageResponse<ResultadoMatchmakingDTO> obtenerResultadosMatchmakingPagina(int page, int size, String q) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/api/donaciones/pendientes")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            PageResponse<ResultadoMatchmakingDTO> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<ResultadoMatchmakingDTO>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener matchmaking paginado desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    public DonacionDTO obtenerDonacionPorId(UUID id) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/api/donaciones/{id}", id)
                    .retrieve()
                    .body(DonacionDTO.class);
        } catch (Exception e) {
            log.error("Error al obtener donación con id {} desde {}: {}", id, baseUrl, e.getMessage());
            return null;
        }
    }

    public List<PersonaDonanteDTO> obtenerDonantes() {
        try {
            return cargarDonantes();
        } catch (Exception e) {
            log.error("Error al obtener donantes desde {}: {}", baseUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

    /** Estado del donante en donaciones. Un 404 se traduce a false; una falla de infraestructura a
     * Optional#empty() para no reconciliar durante una caída. */
    public Optional<Boolean> donanteSigueActivo(UUID id) {
        try {
            PersonaDonanteDTO donante = restClient.get()
                    .uri(baseUrl + "/api/personas/{id}", id)
                    .retrieve()
                    .body(PersonaDonanteDTO.class);
            if (donante == null || donante.getActivo() == null) {
                return Optional.empty();
            }
            return Optional.of(donante.getActivo());
        } catch (org.springframework.web.client.RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return Optional.of(false);
            }
            log.error("No se pudo consultar el donante {} en {}: {}", id, baseUrl, e.getMessage());
            return Optional.empty();
        } catch (Exception e) {
            log.error("No se pudo consultar el donante {} en {}: {}", id, baseUrl, e.getMessage());
            return Optional.empty();
        }
    }

    /** Busca donantes con un medio de contacto EMAIL/MAIL que matchee el correo (case-insensitive). */
    public List<PersonaDonanteDTO> buscarDonantesPorCorreo(String correo) {
        if (correo == null || correo.isBlank()) {
            return Collections.emptyList();
        }

        return cargarDonantes().stream()
                .filter(donante -> donante.getMediosDeContacto() != null)
                .filter(donante -> donante.getMediosDeContacto().stream()
                        .filter(contacto -> contacto != null)
                        .anyMatch(contacto -> ("EMAIL".equalsIgnoreCase(contacto.getTipo())
                                || "MAIL".equalsIgnoreCase(contacto.getTipo()))
                                && contacto.getValor() != null
                                && contacto.getValor().trim().equalsIgnoreCase(correo.trim())))
                .toList();
    }

    /** Busca el perfil de donante por su ID de dominio. */
    public PersonaDonanteDTO obtenerDonantePorId(UUID id) {
        if (id == null) {
            return null;
        }
        try {
            return restClient.get()
                    .uri(baseUrl + "/api/personas/{id}", id)
                    .retrieve()
                    .body(PersonaDonanteDTO.class);
        } catch (Exception e) {
            log.warn("No se pudo obtener el perfil de donante {} desde {}: {}", id, baseUrl, e.getMessage());
            return null;
        }
    }

    /** Mapeo de columnas por defecto para la importación de donantes por CSV (los siete campos lógicos que
     * entiende el backend; la búsqueda de encabezados es case-insensitive). */
    private static final String MAPEOS_CSV_POR_DEFECTO = """
            [
              {"campo":"TIPO_PERSONA","nombresColumnas":["tipo_persona","tipoPersona","tipo persona","tipo"]},
              {"campo":"TIPO_DOC","nombresColumnas":["tipo_doc","tipoDoc","tipo_documento","tipo documento"]},
              {"campo":"DOCUMENTO","nombresColumnas":["documento","nro_documento","numero_documento","nro documento","dni","cuit"]},
              {"campo":"NOMBRE_RAZON_SOCIAL","nombresColumnas":["nombre","apellido","nombre_completo","nombre completo","razon_social","razonSocial","razón social","nombre_razon_social"]},
              {"campo":"EMAIL","nombresColumnas":["email","mail","correo","correo_electronico","correoElectronico"]},
              {"campo":"TELEFONO","nombresColumnas":["telefono","teléfono","tel","celular"]},
              {"campo":"WHATSAPP","nombresColumnas":["whatsapp","wpp","whats app"]}
            ]
            """;

    /** Crea un donante nuevo (POST /api/personas) y devuelve el id asignado, o null si no vino. */
    public UUID crearDonante(Map<String, Object> payload) {
        try {
            String body = restClient.post()
                    .uri(baseUrl + "/api/personas")
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            return extraerUuid(body);
        } catch (Exception e) {
            log.error("Error al crear el donante en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Actualiza los campos indicados preservando los que no se mandan: el PUT del backend reemplaza la persona
     * entera, así que se lee el JSON crudo y se devuelve completo. */
    public void actualizarDonanteCampos(UUID id, Map<String, Object> cambios) {
        try {
            Map<String, Object> actual = restClient.get()
                    .uri(baseUrl + "/api/personas/{id}", id)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
            if (actual == null) {
                throw new IllegalStateException("No se encontró el donante " + id);
            }

            Map<String, Object> payload = new LinkedHashMap<>(actual);
            payload.putAll(cambios);

            restClient.put()
                    .uri(baseUrl + "/api/personas/{id}", id)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al actualizar el donante {} en {}: {}", id, baseUrl, e.getMessage());
            throw e;
        }
    }

    public void eliminarDonante(UUID id) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/api/personas/{id}", id)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al eliminar el donante {} en {}: {}", id, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Sube el CSV a donaciones-service. La importación es asincrónica: devuelve el id con el que después se
     * consulta el reporte en #obtenerReporteImportacion(UUID). */
    public UUID importarDonantesCSV(byte[] contenido, String nombreArchivo) {
        return importarDonantesCSV(contenido, nombreArchivo, null);
    }

    public UUID importarDonantesCSV(byte[] contenido, String nombreArchivo, String mapeosJson) {
        MultiValueMap<String, Object> cuerpo = new LinkedMultiValueMap<>();
        cuerpo.add("file", new ByteArrayResource(contenido) {
            @Override
            public String getFilename() {
                // Sin filename el part viaja como campo de formulario y @RequestPart("file") falla.
                return nombreArchivo == null || nombreArchivo.isBlank() ? "donantes.csv" : nombreArchivo;
            }
        });
        cuerpo.add("mapeos", mapeosJson == null || mapeosJson.isBlank()
                ? MAPEOS_CSV_POR_DEFECTO : mapeosJson);

        try {
            String body = restClient.post()
                    .uri(baseUrl + "/api/personas/importar")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(cuerpo)
                    .retrieve()
                    .body(String.class);
            return extraerUuidPlano(body);
        } catch (Exception e) {
            log.error("Error al importar donantes por CSV en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    public Map<String, Object> obtenerReporteImportacion(UUID importId) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/api/personas/importar/{importId}", importId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.warn("No se pudo obtener el reporte de importación {}: {}", importId, e.getMessage());
            return null;
        }
    }

    /** El endpoint devuelve el UUID "pelado" (con comillas si Jackson lo serializó como string). */
    private static UUID extraerUuidPlano(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(body.trim().replace("\"", ""));
        } catch (IllegalArgumentException e) {
            log.warn("La importación no devolvió un UUID reconocible: {}", body);
            return null;
        }
    }

    private List<PersonaDonanteDTO> cargarDonantes() {
        int pageSize = 100;
        PageResponse<PersonaDonanteDTO> page = restClient.get()
                .uri(baseUrl + "/api/personas?page=0&size={size}", pageSize)
                .retrieve()
                .body(new ParameterizedTypeReference<PageResponse<PersonaDonanteDTO>>() {});
        if (page == null) {
            return Collections.emptyList();
        }

        List<PersonaDonanteDTO> donantes = new ArrayList<>(page.getContent());
        for (int pageNumber = 1; pageNumber < page.getTotalPages(); pageNumber++) {
            PageResponse<PersonaDonanteDTO> nextPage = restClient.get()
                    .uri(baseUrl + "/api/personas?page={page}&size={size}", pageNumber, pageSize)
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<PersonaDonanteDTO>>() {});
            if (nextPage != null) {
                donantes.addAll(nextPage.getContent());
            }
        }
        return donantes;
    }

    public void crearDonacion(FormularioDonacionDTO formulario) {
        restClient.post()
                .uri(baseUrl + "/api/donaciones/formulario")
                .body(formulario)
                .retrieve()
                .toBodilessEntity();
    }

    // Administración de donaciones

    /** Carga el formulario y devuelve las donaciones que generó. */
    public List<DonacionDTO> registrarDonacion(FormularioDonacionDTO formulario) {
        try {
            DonacionDTO[] creadas = restClient.post()
                    .uri(baseUrl + "/api/donaciones/formulario")
                    .body(formulario)
                    .retrieve()
                    .body(DonacionDTO[].class);
            return creadas == null ? Collections.emptyList() : List.of(creadas);
        } catch (Exception e) {
            log.error("Error al registrar la donación en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Actualiza descripción y (si vienen) los bienes. Ver EdicionDonacionDTO.aPayload. */
    public void actualizarDonacion(UUID id, Map<String, Object> payload) {
        try {
            restClient.put()
                    .uri(baseUrl + "/api/donaciones/{id}", id)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al actualizar la donación {} en {}: {}", id, baseUrl, e.getMessage());
            throw e;
        }
    }

    public void eliminarDonacion(UUID id) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/api/donaciones/{id}", id)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al eliminar la donación {} en {}: {}", id, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Cambia el estado por gRPC dejando asentado el motivo en Donacion.historialEstados. */
    public void cambiarEstadoDonacion(UUID id, String nuevoEstado, String justificacion) {
        try {
            donacionesGrpcClient.cambiarEstadoDonacion(id, nuevoEstado, justificacion);
        } catch (Exception e) {
            log.error("Error gRPC al cambiar el estado de la donación {} a {}: {}",
                    id, nuevoEstado, e.getMessage());
            throw e;
        }
    }

    /** Donaciones pendientes de asignación, cada una con su ranking de entidades candidatas. Devuelve lista
     * vacía si donaciones no responde: es una pantalla de sólo lectura. */
    public List<ResultadoMatchmakingDTO> obtenerResultadosMatchmaking() {
        try {
            int pageSize = 100;
            PageResponse<ResultadoMatchmakingDTO> page = restClient.get()
                    .uri(baseUrl + "/api/donaciones/pendientes?page=0&size={size}", pageSize)
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<ResultadoMatchmakingDTO>>() {});
            if (page == null || page.getContent() == null) {
                return Collections.emptyList();
            }

            List<ResultadoMatchmakingDTO> resultados = new ArrayList<>(page.getContent());
            for (int pageNumber = 1; pageNumber < page.getTotalPages(); pageNumber++) {
                PageResponse<ResultadoMatchmakingDTO> nextPage = restClient.get()
                        .uri(baseUrl + "/api/donaciones/pendientes?page={page}&size={size}", pageNumber, pageSize)
                        .retrieve()
                        .body(new ParameterizedTypeReference<PageResponse<ResultadoMatchmakingDTO>>() {});
                if (nextPage != null && nextPage.getContent() != null) {
                    resultados.addAll(nextPage.getContent());
                }
            }
            return resultados;
        } catch (Exception e) {
            log.error("Error al obtener los resultados de matchmaking desde {}: {}", baseUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

    /** Dispara el asignador a demanda sobre todas las donaciones en depósito. Es sincrónico, pero no devuelve
     * nada: para saber qué propuso hay que volver a leer los pendientes. */
    public void ejecutarMatchmaking() {
        try {
            restClient.post()
                    .uri(baseUrl + "/api/donaciones/matchmaking/ejecutar")
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al ejecutar el asignador en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Aprueba una de las propuestas del ranking: asigna la entidad, la suma a la necesidad, pasa la donación
     * por ASIGNADO y LISTA_PARA_ENTREGAR y publica la entrega a logística. */
    public void asignarPropuesta(UUID donacionId, int posicion) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("donacionId", donacionId);
        cuerpo.put("posicionPropuesta", posicion);
        try {
            restClient.post()
                    .uri(baseUrl + "/api/donaciones/asignar")
                    .body(cuerpo)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al asignar la propuesta {} de la donación {} en {}: {}",
                    posicion, donacionId, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Devuelve el UUID del perfil creado (donante/entidad) o null si no se pudo determinar. */
    public UUID registrarUsuario(String tipoRegistro, Map<String, String> datos) {
        return registrarUsuario(tipoRegistro, datos, null);
    }

    /** Variante que vincula el administrador con su cuenta de Keycloak. */
    public UUID registrarUsuario(String tipoRegistro, Map<String, String> datos, String idKeycloak) {
        if (tipoRegistro == null || tipoRegistro.isBlank()) {
            throw new IllegalArgumentException("Seleccioná un tipo de registro válido.");
        }

        Map<String, Object> payload;
        String endpoint;

        switch (tipoRegistro) {
            case "ADMIN" -> {
                requerir(datos, "nombreAMostrar", "nombre", "apellido", "edad", "numeroDeDocumento",
                        "genero", "tipoContacto", "valorContacto");
                payload = new LinkedHashMap<>();
                copiarCamposAObjeto(datos, payload, "nombreAMostrar", "nombre", "apellido", "edad",
                        "numeroDeDocumento", "genero", "email");
                if (idKeycloak != null && !idKeycloak.isBlank()) {
                    payload.put("id", idKeycloak.trim());
                }
                payload.put("medioDeContacto", contacto(datos));
                endpoint = "/api/admins";
            }
            case "DONANTE" -> {
                String tipoPersona = datos.get("tipoPersona");
                if (!"HUMANA".equals(tipoPersona) && !"JURIDICA".equals(tipoPersona)) {
                    throw new IllegalArgumentException("Seleccioná un tipo de persona válido.");
                }
                requerir(datos, "email");
                payload = new LinkedHashMap<>();
                payload.put("tipoPersona", tipoPersona);
                if ("HUMANA".equals(tipoPersona)) {
                    requerir(datos, "nombre", "apellido", "edad", "numeroDeDocumento", "genero");
                    copiarCamposAObjeto(datos, payload, "nombre", "apellido", "edad", "numeroDeDocumento", "genero");
                } else {
                    requerir(datos, "razonSocial", "rubro", "cuit", "tipoJuridico");
                    copiarCamposAObjeto(datos, payload, "razonSocial", "rubro", "cuit", "tipoJuridico");
                }
                // El correo de la cuenta queda siempre como medio de contacto para poder
                // vincular el perfil con donante/admin/entidad.
                List<Map<String, String>> medios = new ArrayList<>();
                Map<String, String> medioElegido = contactoOpcional(datos);
                if (medioElegido != null) {
                    medios.add(medioElegido);
                }
                String email = datos.get("email");
                if (email != null && !email.isBlank()) {
                    String normalizado = email.trim().toLowerCase();
                    boolean yaIncluido = medios.stream().anyMatch(m ->
                            "EMAIL".equalsIgnoreCase(m.get("tipo")) && normalizado.equalsIgnoreCase(m.get("valor")));
                    if (!yaIncluido) {
                        medios.add(Map.of("tipo", "EMAIL", "valor", normalizado));
                    }
                }
                if (!medios.isEmpty()) {
                    payload.put("mediosDeContacto", medios);
                    payload.put("medioPredeterminado", medioElegido != null ? medioElegido : medios.getLast());
                }
                // La dirección es opcional para donantes: solo se envía si hay algo cargado.
                Map<String, Object> direccionDonante = direccion(datos);
                if (!direccionDonante.isEmpty()) {
                    payload.put("direccion", direccionDonante);
                }
                // El front envía la bienvenida cuando termina todo el registro; el backend no.
                String notificar = datos.get("notificarRegistro");
                if (notificar != null) {
                    payload.put("notificarRegistro", Boolean.parseBoolean(notificar));
                }
                endpoint = "/api/personas";
            }
            case "ENTIDAD" -> {
                requerir(datos, "razonSocial", "rubro", "cuit", "tipoJuridico",
                        "calleUno", "altura", "ciudad", "provincia", "pais");
                // El email obligatorio es el de la cuenta (datos de usuario); correoElectronico
                // es alias de compatibilidad con Sofi y apunta al mismo Mail.
                String emailEntidad = primeroNoVacio(datos.get("email"), datos.get("correoElectronico"));
                if (emailEntidad == null) {
                    throw new IllegalArgumentException("Completá todos los campos obligatorios.");
                }
                payload = new LinkedHashMap<>();
                copiarCamposAObjeto(datos, payload, "razonSocial", "rubro", "cuit", "tipoJuridico", "telefono");
                String emailEntidadNormalizado = emailEntidad.trim().toLowerCase();
                payload.put("email", emailEntidadNormalizado);
                payload.put("correoElectronico", emailEntidadNormalizado);
                payload.put("direccion", direccion(datos));
                endpoint = "/api/entidades";
            }
            default -> throw new IllegalArgumentException("Seleccioná un tipo de registro válido.");
        }

        String keycloakSub = datos.get("keycloakSub");
        if (keycloakSub != null && !keycloakSub.isBlank()) {
            payload.put("keycloakSub", keycloakSub.trim());
        }

        try {
            // /api/entidades puede responder el JSON del DTO con Content-Type
            // application/octet-stream. Leer String.class falla porque el converter
            // de texto no acepta ese media type; byte[] sí permite procesar ambos.
            byte[] respuesta = restClient.post()
                    .uri(baseUrl + endpoint)
                    .body(payload)
                    .retrieve()
                    .body(byte[].class);
            String body = respuesta != null
                    ? new String(respuesta, java.nio.charset.StandardCharsets.UTF_8)
                    : null;
            return extraerUuid(body);
        } catch (Exception e) {
            log.error("Error al registrar el perfil en {} (endpoint {}): {}", baseUrl, endpoint, e.getMessage());
            throw e;
        }
    }

    private static UUID extraerUuid(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
            if (node.hasNonNull("id")) {
                return UUID.fromString(node.get("id").asText());
            }
            return null;
        } catch (Exception e) {
            log.warn("No se pudo parsear el id de la respuesta del perfil: {}", e.getMessage());
            return null;
        }
    }

    private RestClient.RequestHeadersSpec<?> conToken(RestClient.RequestHeadersSpec<?> spec) {
        if (internalToken != null && !internalToken.isBlank()) {
            spec.header("X-Internal-Token", internalToken.trim());
        }
        return spec;
    }

    /** Perfiles de donante/entidad/admin vinculados a una cuenta de Keycloak; null si no hay. */
    public IdentidadDTO buscarIdentidadPorSub(String sub) {
        if (sub == null || sub.isBlank()) {
            return null;
        }
        try {
            return (IdentidadDTO) conToken(restClient.get()
                    .uri(baseUrl + "/api/identidades/por-sub/{sub}", sub.trim()))
                    .retrieve()
                    .body(IdentidadDTO.class);
        } catch (Exception e) {
            log.warn("No se pudo resolver la identidad por sub: {}", e.getMessage());
            return null;
        }
    }

    /** Vincula una cuenta de Keycloak con un perfil. Lanza excepción si el vínculo falla. */
    public void vincularIdentidad(String sub, String rol, UUID perfilId) {
        if (sub == null || sub.isBlank() || rol == null || rol.isBlank() || perfilId == null) {
            throw new IllegalArgumentException("sub, rol y perfilId son obligatorios.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sub", sub.trim());
        body.put("rol", rol.trim().toUpperCase());
        body.put("perfilId", perfilId);
        conToken(restClient.post()
                        .uri(baseUrl + "/api/identidades/vincular")
                        .header("Content-Type", "application/json")
                        .body(body))
                .retrieve()
                .toBodilessEntity();
    }

    /** Perfiles de donante/entidad/admin vinculados a un email; null si Donaciones no responde. */
    public IdentidadDTO buscarIdentidadPorEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        try {
            return (IdentidadDTO) conToken(restClient.get()
                    .uri(baseUrl + "/api/identidades/por-email?email={email}", email.trim().toLowerCase()))
                    .retrieve()
                    .body(IdentidadDTO.class);
        } catch (Exception e) {
            log.warn("No se pudo resolver la identidad por email {}: {}", email, e.getMessage());
            return null;
        }
    }

    public List<DonacionDTO> obtenerDonacionesDeDonante(UUID idDonante) {
        try {
            DonacionDTO[] donaciones = restClient.get()
                    .uri(baseUrl + "/api/donaciones/donante/{id}", idDonante)
                    .retrieve()
                    .body(DonacionDTO[].class);
            return donaciones == null ? Collections.emptyList() : List.of(donaciones);
        } catch (Exception e) {
            log.error("Error al obtener donaciones del donante {} desde {}: {}", idDonante, baseUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

    public AdminDTO obtenerAdminPorId(UUID id) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/api/admins/{id}", id)
                    .retrieve()
                    .body(AdminDTO.class);
        } catch (Exception e) {
            log.error("Error al obtener admin con id {} desde {}: {}", id, baseUrl, e.getMessage());
            return null;
        }
    }

    public EntidadBeneficiariaDTO obtenerEntidadPorId(UUID id) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/api/entidades/{id}", id)
                    .retrieve()
                    .body(EntidadBeneficiariaDTO.class);
        } catch (Exception e) {
            log.error("Error al obtener entidad con id {} desde {}: {}", id, baseUrl, e.getMessage());
            return null;
        }
    }

    /** Crea una entidad beneficiaria (POST /api/entidades) y devuelve el id asignado. */
    public UUID crearEntidad(Map<String, Object> payload) {
        try {
            String body = restClient.post()
                    .uri(baseUrl + "/api/entidades")
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            return extraerUuid(body);
        } catch (Exception e) {
            log.error("Error al crear la entidad en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Actualiza la entidad con el payload completo del formulario. El backend pisa solo los datos de la persona
     * jurídica; necesidades y donaciones de la entidad sobreviven. */
    public void actualizarEntidad(UUID id, Map<String, Object> payload) {
        try {
            restClient.put()
                    .uri(baseUrl + "/api/entidades/{id}", id)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al actualizar la entidad {} en {}: {}", id, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Baja lógica de la entidad: el backend la marca inactiva y deja de listarla. */
    public void eliminarEntidad(UUID id) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/api/entidades/{id}", id)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al eliminar la entidad {} en {}: {}", id, baseUrl, e.getMessage());
            throw e;
        }
    }

    public List<DonacionDTO> obtenerDonacionesDeEntidad(UUID idEntidad) {
        try {
            DonacionDTO[] donaciones = restClient.get()
                    .uri(baseUrl + "/api/entidades/{id}/donaciones", idEntidad)
                    .retrieve()
                    .body(DonacionDTO[].class);
            return donaciones == null ? Collections.emptyList() : List.of(donaciones);
        } catch (Exception e) {
            log.error("Error al obtener donaciones de la entidad {} desde {}: {}", idEntidad, baseUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

    public NecesidadDTO crearNecesidad(UUID idEntidad, NecesidadDTO dto) {
        try {
            return restClient.post()
                    .uri(baseUrl + "/api/entidades/{id}/necesidades", idEntidad)
                    .body(dto)
                    .retrieve()
                    .body(NecesidadDTO.class);
        } catch (Exception e) {
            log.error("Error al crear necesidad en la entidad {}: {}", idEntidad, e.getMessage());
            throw e;
        }
    }

    public NecesidadDTO actualizarNecesidad(UUID idEntidad, UUID idNecesidad, NecesidadDTO dto) {
        try {
            return restClient.put()
                    .uri(baseUrl + "/api/entidades/{id}/necesidades/{idNecesidad}", idEntidad, idNecesidad)
                    .body(dto)
                    .retrieve()
                    .body(NecesidadDTO.class);
        } catch (Exception e) {
            log.error("Error al actualizar la necesidad {} de la entidad {}: {}", idNecesidad, idEntidad, e.getMessage());
            throw e;
        }
    }

    public void eliminarNecesidad(UUID idEntidad, UUID idNecesidad) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/api/entidades/{id}/necesidades/{idNecesidad}", idEntidad, idNecesidad)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al eliminar la necesidad {} de la entidad {}: {}", idNecesidad, idEntidad, e.getMessage());
            throw e;
        }
    }

    private static String primeroNoVacio(String... valores) {
        if (valores == null) {
            return null;
        }
        for (String valor : valores) {
            if (valor != null && !valor.isBlank()) {
                return valor;
            }
        }
        return null;
    }

    private static Map<String, String> contacto(Map<String, String> datos) {
        return Map.of("tipo", datos.get("tipoContacto"), "valor", datos.get("valorContacto"));
    }

    private static Map<String, String> contactoOpcional(Map<String, String> datos) {
        String valor = datos.get("valorContacto");
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String tipo = datos.get("tipoContacto");
        if (tipo == null || tipo.isBlank()) {
            tipo = "EMAIL";
        }
        return Map.of("tipo", tipo.trim().toUpperCase(), "valor", valor.trim());
    }

    private static Map<String, Object> direccion(Map<String, String> datos) {
        Map<String, Object> direccion = new LinkedHashMap<>();
        copiarCamposAObjeto(datos, direccion, "calleUno", "calleDos", "altura", "piso", "departamento",
                "ciudad", "provincia", "pais");
        return direccion;
    }

    private static void copiarCamposAObjeto(Map<String, String> origen, Map<String, Object> destino, String... campos) {
        for (String campo : campos) {
            String valor = origen.get(campo);
            if (valor != null && !valor.isBlank()) {
                destino.put(campo, valor);
            }
        }
    }

    private static void requerir(Map<String, String> datos, String... campos) {
        for (String campo : campos) {
            if (datos.get(campo) == null || datos.get(campo).isBlank()) {
                throw new IllegalArgumentException("Completá todos los campos obligatorios.");
            }
        }
    }

    /** Necesidades de una entidad; la entidad las trae aparte para no serializar el grafo completo. */
    public List<NecesidadDTO> obtenerNecesidadesDeEntidad(UUID idEntidad) {
        try {
            NecesidadDTO[] necesidades = restClient.get()
                    .uri(baseUrl + "/api/entidades/{id}/necesidades", idEntidad)
                    .retrieve()
                    .body(NecesidadDTO[].class);
            return necesidades == null ? Collections.emptyList() : List.of(necesidades);
        } catch (Exception e) {
            log.warn("No se pudieron obtener las necesidades de la entidad {}: {}", idEntidad, e.getMessage());
            return Collections.emptyList();
        }
    }

    /** Página de entidades activas con búsqueda y filtro por necesidades activas. */
    public PageResponse<EntidadBeneficiariaDTO> obtenerEntidadesPagina(int page, int size, String q, Boolean conNecesidades) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/api/entidades")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            if (conNecesidades != null) {
                builder.queryParam("conNecesidades", conNecesidades);
            }
            PageResponse<EntidadBeneficiariaDTO> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<EntidadBeneficiariaDTO>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener entidades paginadas desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    public List<EntidadBeneficiariaDTO> obtenerEntidades() {
        try {
            int pageSize = 100;
            PageResponse<EntidadBeneficiariaDTO> page = restClient.get()
                    .uri(baseUrl + "/api/entidades?page=0&size={size}", pageSize)
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<EntidadBeneficiariaDTO>>() {});
            if (page == null) {
                return Collections.emptyList();
            }

            List<EntidadBeneficiariaDTO> entidades = new ArrayList<>(page.getContent());
            for (int pageNumber = 1; pageNumber < page.getTotalPages(); pageNumber++) {
                PageResponse<EntidadBeneficiariaDTO> nextPage = restClient.get()
                        .uri(baseUrl + "/api/entidades?page={page}&size={size}", pageNumber, pageSize)
                        .retrieve()
                        .body(new ParameterizedTypeReference<PageResponse<EntidadBeneficiariaDTO>>() {});
                if (nextPage != null) {
                    entidades.addAll(nextPage.getContent());
                }
            }
            return entidades;
        } catch (Exception e) {
            log.error("Error al obtener entidades desde {}: {}", baseUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

}
