package ar.edu.utn.frba.ddsi.front.utils;

import ar.edu.utn.frba.ddsi.front.dto.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Metadatos y enlaces de paginación calculados en el servidor para las listas de administración. */
@Getter
public class PaginaAdmin<T> {

    private final List<T> contenido;
    private final int pagina;
    private final int tamano;
    private final int totalPaginas;
    private final long totalElementos;
    private final int desde;
    private final int hasta;
    private final boolean tieneAnterior;
    private final boolean tieneSiguiente;
    private final String urlAnterior;
    private final String urlSiguiente;
    private final List<Enlace> enlaces;

    private PaginaAdmin(List<T> contenido, int pagina, int tamano, long totalElementos,
                        String pageParam, HttpServletRequest request) {
        this.contenido = contenido == null ? List.of() : contenido;
        this.pagina = Math.max(0, pagina);
        this.tamano = tamano <= 0 ? 10 : tamano;
        this.totalElementos = Math.max(0, totalElementos);
        this.totalPaginas = Math.max(1, (int) Math.ceil((double) this.totalElementos / this.tamano));
        this.desde = this.totalElementos == 0 ? 0 : (int) Math.min(this.totalElementos, (long) this.pagina * this.tamano + 1);
        this.hasta = (int) Math.min(this.totalElementos, (long) (this.pagina + 1) * this.tamano);
        this.tieneAnterior = this.pagina > 0;
        this.tieneSiguiente = this.pagina + 1 < this.totalPaginas;
        this.urlAnterior = this.tieneAnterior ? urlPara(request, pageParam, this.pagina - 1) : null;
        this.urlSiguiente = this.tieneSiguiente ? urlPara(request, pageParam, this.pagina + 1) : null;

        List<Enlace> resultado = new ArrayList<>();
        if (this.totalPaginas <= 7) {
            for (int i = 0; i < this.totalPaginas; i++) {
                resultado.add(enlace(request, pageParam, i, this.pagina));
            }
        } else {
            TreeSet<Integer> visibles = new TreeSet<>();
            visibles.add(0);
            visibles.add(this.totalPaginas - 1);
            for (int i = Math.max(0, this.pagina - 1); i <= Math.min(this.totalPaginas - 1, this.pagina + 1); i++) {
                visibles.add(i);
            }
            for (int i : visibles) {
                resultado.add(enlace(request, pageParam, i, this.pagina));
            }
        }
        this.enlaces = resultado;
    }

    public static <T> PaginaAdmin<T> from(PageResponse<T> respuesta, int pagina, int tamano,
                                          String pageParam, HttpServletRequest request) {
        if (respuesta == null) {
            return new PaginaAdmin<>(List.of(), pagina, tamano, 0, pageParam, request);
        }
        return new PaginaAdmin<>(respuesta.getContent(), pagina, tamano, respuesta.getTotalElements(),
                pageParam, request);
    }

    public static <T> PaginaAdmin<T> fromElementos(List<T> contenido, int pagina, int tamano,
                                                   long totalElementos, String pageParam,
                                                   HttpServletRequest request) {
        return new PaginaAdmin<>(contenido, pagina, tamano, totalElementos, pageParam, request);
    }

    private static <T> Enlace enlace(HttpServletRequest request, String pageParam, int numero, int paginaActual) {
        return new Enlace(numero + 1, urlPara(request, pageParam, numero), numero == paginaActual);
    }

    private static String urlPara(HttpServletRequest request, String pageParam, int numero) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(request.getRequestURI());
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            if (entry.getKey().equals(pageParam)) {
                continue;
            }
            String[] valores = entry.getValue();
            if (valores != null) {
                for (String valor : valores) {
                    if (valor != null) {
                        builder.queryParam(entry.getKey(), valor);
                    }
                }
            }
        }
        builder.queryParam(pageParam, numero);
        return builder.encode().build().toUriString();
    }

    @Getter
    @AllArgsConstructor
    public static class Enlace {
        private final int numero;
        private final String url;
        private final boolean actual;
    }
}
