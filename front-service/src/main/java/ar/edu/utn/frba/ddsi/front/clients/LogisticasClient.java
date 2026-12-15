package ar.edu.utn.frba.ddsi.front.clients;

import ar.edu.utn.frba.ddsi.front.config.RequestIdInterceptor;
import ar.edu.utn.frba.ddsi.front.dto.CamionDTO;
import ar.edu.utn.frba.ddsi.front.dto.ChoferDTO;
import ar.edu.utn.frba.ddsi.front.dto.PageResponse;
import ar.edu.utn.frba.ddsi.front.dto.logistica.LogisticaDTOs;
import com.fasterxml.jackson.databind.JsonNode;
import io.grpc.StatusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Cliente de logisticas-service. Usa REST para consultas y gRPC para actualizar el estado de una entrega.
 * Si el servicio no responde, varias consultas degradan a modo demo. */
@Component
public class LogisticasClient {

    private static final Logger log = LoggerFactory.getLogger(LogisticasClient.class);

    private final RestClient restClient;
    private final RestClient clientePatch;
    private final LogisticaGrpcClient logisticaGrpcClient;
    private final String baseUrl;

    public LogisticasClient(RestClient restClient,
                            RestClient.Builder restClientBuilder,
                            @Lazy LogisticaGrpcClient logisticaGrpcClient,
                            @Value("${servicio.logisticas.url}") String baseUrl) {
        this.restClient = restClient;
        this.logisticaGrpcClient = logisticaGrpcClient;
        // El RestClient de la aplicación usa SimpleClientHttpRequestFactory (HttpURLConnection),
        // que no soporta PATCH. Usamos JdkClientHttpRequestFactory para los PATCH.
        this.clientePatch = restClientBuilder
                .requestFactory(new JdkClientHttpRequestFactory())
                .requestInterceptor(new RequestIdInterceptor())
                .build();
        this.baseUrl = baseUrl;
    }

    /** Ítems de entrega del depósito. Ojo: es un listado global; filtrar por entidadDestino en el front. */
    public LogisticaDTOs.Bienes obtenerBienes() {
        try {
            PageResponse<LogisticaDTOs.Bien> page = restClient.get()
                    .uri(baseUrl + "/entregas?page=0&size=200")
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<LogisticaDTOs.Bien>>() {});
            if (page == null || page.getContent() == null) {
                return new LogisticaDTOs.Bienes();
            }
            LogisticaDTOs.Bienes bienes = new LogisticaDTOs.Bienes();
            bienes.setBienes(page.getContent());
            bienes.setIdsDonaciones(page.getContent().stream()
                    .map(LogisticaDTOs.Bien::getIdDonacion)
                    .filter(java.util.Objects::nonNull)
                    .toList());
            return bienes;
        } catch (Exception e) {
            log.error("Error al obtener entregas desde {}: {}", baseUrl, e.getMessage());
            return null;
        }
    }

    /** Bien por id de donación: el id de ítem de entrega es el id de la donación. */
    public LogisticaDTOs.Bien obtenerBienPorDonacion(UUID idDonacion) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/entregas/{id}", idDonacion)
                    .retrieve()
                    .body(LogisticaDTOs.Bien.class);
        } catch (Exception e) {
            log.warn("No se encontró entrega para la donación {} o el servicio no respondió: {}", idDonacion, e.getMessage());
            return null;
        }
    }

    /** gRPC: actualizar el estado de una entrega dentro de su ciclo logístico. */
    public String actualizarEstadoEntrega(UUID idDonacion, LogisticaDTOs.ActualizacionEntrega dto) {
        try {
            return logisticaGrpcClient.actualizarEstadoEntrega(idDonacion, dto.getEstado(),
                    dto.getFotoUrl(), dto.getJustificacion());
        } catch (StatusRuntimeException e) {
            log.error("Error gRPC al actualizar el estado de la entrega {}: {} [{}]",
                    idDonacion, e.getStatus().getDescription(), e.getStatus().getCode());
            throw traducir(e);
        } catch (Exception e) {
            log.error("Error gRPC al actualizar el estado de la entrega {}: {}", idDonacion, e.getMessage());
            throw e;
        }
    }

    /** Las vistas muestran el mensaje de las excepciones de dominio, así que el motivo que devuelve logística
     * tiene que viajar en el mensaje. */
    private static RuntimeException traducir(StatusRuntimeException e) {
        String detalle = e.getStatus().getDescription();
        boolean hayDetalle = detalle != null && !detalle.isBlank();
        return switch (e.getStatus().getCode()) {
            case INVALID_ARGUMENT, FAILED_PRECONDITION, NOT_FOUND -> new IllegalArgumentException(
                    hayDetalle ? detalle : "Logística rechazó el cambio de estado de la entrega.");
            case UNAVAILABLE, DEADLINE_EXCEEDED -> new IllegalStateException(
                    "Logística no respondió a tiempo. Reintentá en unos segundos.");
            case RESOURCE_EXHAUSTED -> new IllegalStateException(
                    "Se alcanzó el límite de llamadas internas. Esperá unos segundos y reintentá.");
            case PERMISSION_DENIED, UNAUTHENTICATED -> new IllegalStateException(
                    "El canal interno con logística rechazó la identidad del front.");
            default -> new IllegalStateException("No se pudo actualizar la entrega en logística.");
        };
    }

    /** Camiones de la flota. Devuelve lista vacía si el servicio no responde. */
    public List<CamionDTO> obtenerCamiones() {
        try {
            PageResponse<CamionDTO> page = restClient.get()
                    .uri(baseUrl + "/camiones?page=0&size=200")
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<CamionDTO>>() {});
            return page != null && page.getContent() != null ? page.getContent() : List.of();
        } catch (Exception e) {
            log.error("Error al obtener camiones desde {}: {}", baseUrl, e.getMessage());
            return List.of();
        }
    }

    /** Página de camiones para el panel administrativo. */
    public PageResponse<CamionDTO> obtenerCamionesPagina(int page, int size, String q, Boolean disponible) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/camiones")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            if (disponible != null) {
                builder.queryParam("disponible", disponible);
            }
            PageResponse<CamionDTO> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<CamionDTO>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener camiones paginados desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** Página de choferes activos para el panel administrativo. */
    public PageResponse<ChoferDTO> obtenerChoferesPagina(int page, int size, String q, Boolean disponible) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/choferes")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            if (disponible != null) {
                builder.queryParam("disponible", disponible);
            }
            PageResponse<ChoferDTO> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<ChoferDTO>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener choferes paginados desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** Página de rutas con búsqueda por patente y filtro por estado. */
    public PageResponse<LogisticaDTOs.Ruta> obtenerRutasPagina(int page, int size, String q, String estado) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/rutas")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            if (estado != null && !estado.isBlank()) {
                builder.queryParam("estado", estado.trim());
            }
            PageResponse<LogisticaDTOs.Ruta> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<LogisticaDTOs.Ruta>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener rutas paginadas desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** Página de entregas no recibidas para el panel administrativo. */
    public PageResponse<LogisticaDTOs.Bien> obtenerEntregasNoRecibidasPagina(int page, int size, String q) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl + "/entregas/no-recibidas/paginado")
                    .queryParam("page", page)
                    .queryParam("size", size);
            if (q != null && !q.isBlank()) {
                builder.queryParam("q", q.trim());
            }
            PageResponse<LogisticaDTOs.Bien> respuesta = restClient.get()
                    .uri(builder.encode().build().toUri())
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<LogisticaDTOs.Bien>>() {});
            return respuesta != null ? respuesta : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener entregas no recibidas paginadas desde {}: {}", baseUrl, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** Rutas generadas. El listado es global; filtrar por chofer o paradas[].direccion.idEntidad en el front. */
    public List<LogisticaDTOs.Ruta> obtenerRutas() {
        try {
            int pageNumber = 0;
            int pageSize = 200;
            List<LogisticaDTOs.Ruta> rutas = new ArrayList<>();
            while (true) {
                PageResponse<LogisticaDTOs.Ruta> page = restClient.get()
                        .uri(baseUrl + "/rutas?page={page}&size={size}", pageNumber, pageSize)
                        .retrieve()
                        .body(new ParameterizedTypeReference<PageResponse<LogisticaDTOs.Ruta>>() {});
                if (page == null || page.getContent() == null || page.getContent().isEmpty()) {
                    break;
                }
                rutas.addAll(page.getContent());
                if (pageNumber + 1 >= page.getTotalPages()) {
                    break;
                }
                pageNumber++;
            }
            return rutas;
        } catch (Exception e) {
            log.error("Error al obtener rutas desde {}: {}", baseUrl, e.getMessage());
            return List.of();
        }
    }

    /** Choferes de la flota. Devuelve lista vacía si el servicio no responde. */
    public List<ChoferDTO> obtenerChoferes() {
        try {
            PageResponse<ChoferDTO> page = restClient.get()
                    .uri(baseUrl + "/choferes?page=0&size=200")
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<ChoferDTO>>() {});
            return page != null && page.getContent() != null ? page.getContent() : List.of();
        } catch (Exception e) {
            log.error("Error al obtener choferes desde {}: {}", baseUrl, e.getMessage());
            return List.of();
        }
    }

    /** Actualiza los datos editables del chofer (nombre y disponibilidad). */
    public ChoferDTO actualizarChofer(ChoferDTO chofer) {
        if (chofer == null || chofer.getIdChofer() == null) {
            throw new IllegalArgumentException("El chofer a actualizar necesita un identificador.");
        }
        return restClient.put()
                .uri(baseUrl + "/choferes/{id}", chofer.getIdChofer())
                .body(chofer)
                .retrieve()
                .body(ChoferDTO.class);
    }

    /** Rutas activas (programadas o en curso) para mapas de donante y entidad. */
    public List<LogisticaDTOs.Ruta> obtenerRutasActivas() {
        try {
            List<LogisticaDTOs.Ruta> rutas = restClient.get()
                    .uri(baseUrl + "/rutas/activas")
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<LogisticaDTOs.Ruta>>() {});
            return rutas != null ? rutas : List.of();
        } catch (Exception e) {
            log.error("Error al obtener rutas activas desde {}: {}", baseUrl, e.getMessage());
            return List.of();
        }
    }

    /** Ruta activa (en curso o programada) del chofer; null si no tiene. */
    public LogisticaDTOs.Ruta obtenerRutaActivaDelChofer(UUID idChofer) {
        try {
            var response = restClient.get()
                    .uri(baseUrl + "/rutas/chofer/{id}/activa", idChofer)
                    .retrieve()
                    .toEntity(LogisticaDTOs.Ruta.class);
            return response.getBody();
        } catch (Exception e) {
            log.error("Error al obtener la ruta activa del chofer {}: {}", idChofer, e.getMessage());
            return null;
        }
    }

    /** Historial paginado de rutas del chofer. Devuelve una página vacía si falla. */
    public PageResponse<LogisticaDTOs.Ruta> obtenerHistorialDelChofer(UUID idChofer, int page, int size) {
        try {
            PageResponse<LogisticaDTOs.Ruta> resultado = restClient.get()
                    .uri(baseUrl + "/rutas/chofer/{id}?page={page}&size={size}", idChofer, page, size)
                    .retrieve()
                    .body(new ParameterizedTypeReference<PageResponse<LogisticaDTOs.Ruta>>() {});
            return resultado != null ? resultado : new PageResponse<>();
        } catch (Exception e) {
            log.error("Error al obtener el historial del chofer {}: {}", idChofer, e.getMessage());
            return new PageResponse<>();
        }
    }

    /** El chofer informa el inicio de su ruta programada. */
    public void iniciarRuta(UUID idChofer) {
        try {
            clientePatch.patch()
                    .uri(baseUrl + "/rutas/chofer/{id}/iniciar", idChofer)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al iniciar la ruta del chofer {}: {}", idChofer, e.getMessage());
            throw e;
        }
    }

    /** El chofer actualiza su disponibilidad desde su perfil. */
    public void cambiarDisponibilidadChofer(UUID idChofer, boolean disponible) {
        java.util.Map<String, Boolean> body = java.util.Map.of("disponible", disponible);
        try {
            clientePatch.patch()
                    .uri(baseUrl + "/choferes/{id}/estado", idChofer)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al cambiar disponibilidad del chofer {}: {}", idChofer, e.getMessage());
            throw e;
        }
    }

    /** El chofer finaliza su ruta activa; las entregas no confirmadas vuelven a depósito. */
    public void terminarRuta(UUID idChofer) {
        try {
            clientePatch.patch()
                    .uri(baseUrl + "/rutas/chofer/{id}/terminar", idChofer)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al terminar la ruta del chofer {}: {}", idChofer, e.getMessage());
            if (e instanceof RestClientResponseException response && response.getStatusCode().value() == 409) {
                throw new IllegalStateException(response.getResponseBodyAsString());
            }
            throw e;
        }
    }

    /** Dispara la planificación manual de rutas en logística. */
    public String planificarRutasManual() {
        try {
            String response = restClient.post()
                    .uri(baseUrl + "/PlanificacionRutas/planificar-manual")
                    .retrieve()
                    .body(String.class);
            return response != null ? response : "Planificación iniciada.";
        } catch (Exception e) {
            log.error("Error al disparar la planificación manual en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Detalle crudo de una ruta; lo consume la vista pública de seguimiento. */
    public JsonNode obtenerRuta(UUID idRuta) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/rutas/{id}", idRuta)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception e) {
            log.error("Error al obtener la ruta {} desde {}: {}", idRuta, baseUrl, e.getMessage());
            return null;
        }
    }

    /** Entregas NO_RECIBIDA (pendientes de revisión). */
    public LogisticaDTOs.Bienes obtenerEntregasNoRecibidas() {
        try {
            return restClient.get()
                    .uri(baseUrl + "/entregas/no-recibidas")
                    .retrieve()
                    .body(LogisticaDTOs.Bienes.class);
        } catch (Exception e) {
            log.error("Error al obtener entregas no recibidas desde {}: {}", baseUrl, e.getMessage());
            return null;
        }
    }

    /** Crea un camión (POST /api/camiones). */
    public CamionDTO crearCamion(CamionDTO camion) {
        try {
            return restClient.post()
                    .uri(baseUrl + "/camiones")
                    .body(camion)
                    .retrieve()
                    .body(CamionDTO.class);
        } catch (Exception e) {
            log.error("Error al crear el camión en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Actualiza un camión (PUT /api/camiones/{patente}). */
    public CamionDTO actualizarCamion(String patente, CamionDTO camion) {
        try {
            return restClient.put()
                    .uri(baseUrl + "/camiones/{patente}", patente)
                    .body(camion)
                    .retrieve()
                    .body(CamionDTO.class);
        } catch (Exception e) {
            log.error("Error al actualizar el camión {} en {}: {}", patente, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Elimina un camión (DELETE /api/camiones/{patente}). */
    public void eliminarCamion(String patente) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/camiones/{patente}", patente)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al eliminar el camión {} en {}: {}", patente, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Crea un chofer (POST /api/choferes). */
    public ChoferDTO crearChofer(ChoferDTO chofer) {
        try {
            return restClient.post()
                    .uri(baseUrl + "/choferes")
                    .body(chofer)
                    .retrieve()
                    .body(ChoferDTO.class);
        } catch (Exception e) {
            log.error("Error al crear el chofer en {}: {}", baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Elimina un chofer (DELETE /api/choferes/{id}). */
    public void eliminarChofer(UUID idChofer) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/choferes/{id}", idChofer)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Error al eliminar el chofer {} en {}: {}", idChofer, baseUrl, e.getMessage());
            throw e;
        }
    }

    /** Cambia disponibilidad (PATCH /api/camiones/{patente}/estado). */
    public String cambiarDisponibilidad(String patente, boolean disponible) {
        java.util.Map<String, Boolean> body = new java.util.HashMap<>();
        try {
            body.put("disponible", disponible);
            String response = clientePatch.patch()
                    .uri(baseUrl + "/camiones/{patente}/estado", patente)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return response != null ? response : "Estado actualizado correctamente.";
        } catch (Exception e) {
            log.error("Error al cambiar disponibilidad del camión {} en {}: {}", patente, baseUrl, e.getMessage());
            throw e;
        }
    }
}
