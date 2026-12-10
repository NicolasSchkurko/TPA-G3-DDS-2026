package ar.edu.utn.frba.ddsi.front.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Vista consolidada del seguimiento de entregas activas de una entidad. */
@Getter
@Setter
@NoArgsConstructor
public class SeguimientoDTO {
    private boolean ubicacionSimulada = true;
    private String generadoEn;
    private List<EntregaActiva> entregas = new ArrayList<>();
    private List<CamionEnRuta> camiones = new ArrayList<>();
    private Double depositoLat;
    private Double depositoLng;
    private String depositoEtiqueta;

    @Getter @Setter @NoArgsConstructor
    public static class EntregaActiva {
        private UUID idDonacion;
        private String estado;
        private Integer cantidad;
        private String unidadDeMedida;
        private String destino;
        private String zona;
        private Double lat;
        private Double lng;

        /** Etiqueta legible del estado logístico del ítem (no el enum crudo). */
        public String etiquetaEstado() {
            if (estado == null || estado.isBlank()) {
                return "Sin estado";
            }
            return switch (estado.toUpperCase()) {
                case "PENDIENTE" -> "Pendiente";
                case "EN_CAMINO" -> "En camino";
                case "RECIBIDA" -> "Recepción confirmada";
                case "ENTREGADA" -> "Entregada";
                case "NO_RECIBIDA" -> "No recibida";
                case "REINGRESADA" -> "Reingresada";
                default -> ar.edu.utn.frba.ddsi.front.utils.Etiquetas.humanizar(estado);
            };
        }

        /** Clase del chip según el estado: verde cuando ya está confirmada/entregada. */
        public String claseChip() {
            if (estado == null || estado.isBlank()) {
                return "chip-info";
            }
            return switch (estado.toUpperCase()) {
                case "EN_CAMINO" -> "chip-warning";
                case "RECIBIDA", "ENTREGADA" -> "chip-success";
                case "NO_RECIBIDA" -> "chip-danger";
                default -> "chip-info";
            };
        }
    }

    @Getter @Setter @NoArgsConstructor
    public static class CamionEnRuta {
        private String patente;
        private String chofer;
        private String estadoRuta;
        private Double lat;
        private Double lng;
        private String ultimaActualizacion; // ISO-8601
        private Integer etaMinutos;
        private String urlSeguimiento;
        /** Token opaco para abrir el mapa completo sin exponer el UUID de la ruta. */
        private String tokenSeguimiento;
        private Integer paradaActual;
        private String destino;
        private List<List<Double>> trazado = new ArrayList<>();
        private List<UUID> donaciones = new ArrayList<>();
        /** Imágenes reales de las donaciones de la ruta (para el popup del camión en los mapas). */
        private List<DetalleDonacion> detalleDonaciones = new ArrayList<>();

        /** Etiqueta legible del estado de la ruta (EN_CURSO -> "En curso"). */
        public String etiquetaEstadoRuta() {
            if (estadoRuta == null || estadoRuta.isBlank()) {
                return "Sin estado";
            }
            return switch (estadoRuta.toUpperCase()) {
                case "PROGRAMADA" -> "Programada";
                case "EN_CURSO" -> "En curso";
                case "FINALIZADA" -> "Finalizada";
                default -> ar.edu.utn.frba.ddsi.front.utils.Etiquetas.humanizar(estadoRuta);
            };
        }
    }

    @Getter @Setter @NoArgsConstructor
    public static class DetalleDonacion {
        private UUID id;
        private String imagen;
        private String imagenRespaldo;
    }
}
