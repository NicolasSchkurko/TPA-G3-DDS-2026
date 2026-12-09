package ar.edu.utn.frba.ddsi.donaciones.clients;

import ar.edu.utn.frba.ddsi.donaciones.dto.georef.GeorefDTOs;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/** Respaldo opcional de Georef usando la búsqueda pública de OpenStreetMap. */
@Service
public class NominatimClient {

    private static final Logger log = LoggerFactory.getLogger(NominatimClient.class);
    private static final long INTERVALO_MINIMO_MS = 15_000L; // Máximo 4 consultas por minuto.
    private static final String USER_AGENT =
            "DonaTrack/1.0 (+https://github.com/NicolasSchkurko/TPA-G3-DDS-2026)";

    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final boolean habilitado;
    private final ConcurrentMap<String, Optional<GeorefDTOs.Resultado>> cache = new ConcurrentHashMap<>();
    private long ultimaConsultaMs;

    public NominatimClient(
            RestTemplate restTemplate,
            @Value("${geocoding.nominatim.url:https://nominatim.openstreetmap.org}") String baseUrl,
            @Value("${geocoding.nominatim.enabled:false}") boolean habilitado) {
        this.restTemplate = restTemplate;
        this.baseUrl = baseUrl;
        this.habilitado = habilitado;
    }

    public boolean isEnabled() {
        return habilitado;
    }

    /** Busca cada dirección una vez, respetando el límite del servicio público y cacheando resultados. */
    public List<GeorefDTOs.Resultado> buscar(List<GeorefDTOs.Consulta> consultas) {
        if (!habilitado || consultas == null || consultas.isEmpty()) {
            return List.of();
        }
        List<GeorefDTOs.Resultado> resultados = new ArrayList<>(consultas.size());
        for (GeorefDTOs.Consulta consulta : consultas) {
            resultados.add(buscarUna(consulta));
        }
        return resultados;
    }

    private GeorefDTOs.Resultado buscarUna(GeorefDTOs.Consulta consulta) {
        String clave = clave(consulta);
        Optional<GeorefDTOs.Resultado> cacheado = cache.get(clave);
        if (cacheado != null) {
            return cacheado.orElseGet(() -> new GeorefDTOs.Resultado(List.of()));
        }

        esperarTurno();
        URI uri = UriComponentsBuilder.fromUriString(baseUrl.replaceAll("/+$", "") + "/search")
                .queryParam("street", consulta.direccion())
                .queryParamIfPresent("city", Optional.ofNullable(consulta.localidad()))
                .queryParamIfPresent("state", Optional.ofNullable(consulta.provincia()))
                .queryParam("country", "Argentina")
                .queryParam("format", "jsonv2")
                .queryParam("limit", 1)
                .build()
                .encode()
                .toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        headers.set(HttpHeaders.USER_AGENT, USER_AGENT);
        try {
            ResultadoNominatim[] encontrados = restTemplate.exchange(
                    uri, HttpMethod.GET, new HttpEntity<>(headers), ResultadoNominatim[].class).getBody();
            GeorefDTOs.Resultado resultado = convertir(encontrados);
            cache.putIfAbsent(clave, Optional.of(resultado));
            return resultado;
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("Nominatim no respondió para una dirección; queda pendiente para el próximo reintento: {}",
                    e.getMessage());
            throw new GeorefException("No se pudo consultar el geocodificador de respaldo", e);
        }
    }

    private synchronized void esperarTurno() {
        long espera = INTERVALO_MINIMO_MS - (System.currentTimeMillis() - ultimaConsultaMs);
        if (espera > 0) {
            try {
                Thread.sleep(espera);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GeorefException("Se interrumpió la espera para consultar Nominatim", e);
            }
        }
        ultimaConsultaMs = System.currentTimeMillis();
    }

    private static GeorefDTOs.Resultado convertir(ResultadoNominatim[] encontrados) {
        if (encontrados == null || encontrados.length == 0) {
            return new GeorefDTOs.Resultado(List.of());
        }
        try {
            double latitud = Double.parseDouble(encontrados[0].lat());
            double longitud = Double.parseDouble(encontrados[0].lon());
            return new GeorefDTOs.Resultado(List.of(
                    new GeorefDTOs.Direccion(new GeorefDTOs.Ubicacion(latitud, longitud))));
        } catch (RuntimeException e) {
            return new GeorefDTOs.Resultado(List.of());
        }
    }

    private static String clave(GeorefDTOs.Consulta consulta) {
        return String.join("|", normalizar(consulta.direccion()), normalizar(consulta.localidad()),
                normalizar(consulta.provincia()));
    }

    private static String normalizar(String valor) {
        return valor == null ? "" : valor.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public record ResultadoNominatim(String lat, String lon) {
    }
}
