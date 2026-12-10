package ar.edu.utn.frba.ddsi.front.dto.logistica;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** DTOs de lectura alineados con logisticas-service. Tolera campos faltantes. */
public final class LogisticaDTOs {

    private LogisticaDTOs() {
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DireccionLogistica {
        private UUID idEntidad;
        private String calleUno;
        private String calleDos;
        private Integer altura;
        private String ciudad;
        private String provincia;
        private String pais;
        private Double latitud;
        private Double longitud;

        public String etiqueta() {
            String calle = calleUno != null ? calleUno : "";
            String alturaStr = altura != null ? String.valueOf(altura) : "";
            String base = (calle + " " + alturaStr).trim();
            return base.isBlank() ? (ciudad != null ? ciudad : "Sin dirección") : base;
        }

        public String zona() {
            return ciudad != null && !ciudad.isBlank() ? ciudad : "CABA";
        }
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EventoLogistica {
        private Long id;
        private String tipoEvento;
        private String referenciaId;
        private String justificacion;
        private String payloadJson;
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Bien {
        private UUID idDonacion;
        private Integer cantidad;
        private String unidadDeMedida;
        private String estado;
        private LocalDateTime fechaCambioEstado;
        private String fotoComprobante;
        private String fotoRecepcion;
        private DireccionLogistica entidadDestino;
        private List<EventoLogistica> eventos = List.of();

        public UUID idEntidadDestino() {
            return entidadDestino != null ? entidadDestino.getIdEntidad() : null;
        }

        public boolean estadoActivo() {
            if (estado == null) {
                return false;
            }
            return switch (estado.toUpperCase()) {
                case "PENDIENTE", "EN_CAMINO", "RECIBIDA" -> true;
                default -> false;
            };
        }

        public String etiquetaEstado() {
            if (estado == null || estado.isBlank()) {
                return "Sin estado";
            }
            return switch (estado.toUpperCase()) {
                case "PENDIENTE" -> "Pendiente";
                case "EN_CAMINO" -> "En camino";
                case "RECIBIDA" -> "Recepción confirmada · lista para cerrar";
                case "ENTREGADA" -> "Entregada";
                case "NO_RECIBIDA" -> "No recibida";
                case "REINGRESADA" -> "Reingresada";
                default -> ar.edu.utn.frba.ddsi.front.utils.Etiquetas.humanizar(estado);
            };
        }

        /** Clase de chip correspondiente al estado logístico del bien. */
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
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Bienes {
        private List<UUID> idsDonaciones = List.of();
        private List<Bien> bienes = List.of();
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Camion {
        private UUID idChofer;
        private String patente;
        private Boolean disponible;
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Parada {
        private DireccionLogistica direccion;
        private Bienes items;

        public UUID idEntidadDestino() {
            return direccion != null ? direccion.getIdEntidad() : null;
        }
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Ruta {
        private UUID idRuta;
        private Camion camionAsignado;
        private LocalDate fechaProgramada;
        private String estado;
        private String urlSeguimiento;
        private List<Parada> paradas = List.of();
        private Deposito deposito;
        /** Token opaco que genera el front para enlazar el mapa sin exponer el UUID. */
        private String tokenSeguimiento;

        public boolean enCurso() {
            return estado != null && estado.equalsIgnoreCase("EN_CURSO");
        }

        public boolean contieneEntidad(UUID idEntidad) {
            if (idEntidad == null || paradas == null) {
                return false;
            }
            return paradas.stream().anyMatch(p -> idEntidad.equals(p.idEntidadDestino()));
        }

        public String patente() {
            return camionAsignado != null && camionAsignado.getPatente() != null ? camionAsignado.getPatente() : "Sin asignar";
        }

        public String estadoEtiqueta() {
            if (estado == null) {
                return "Sin estado";
            }
            return switch (estado.toUpperCase()) {
                case "PROGRAMADA" -> "Programada";
                case "EN_CURSO" -> "En curso";
                case "FINALIZADA" -> "Finalizada";
                default -> ar.edu.utn.frba.ddsi.front.utils.Etiquetas.humanizar(estado);
            };
        }
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Deposito {
        private Double latitud;
        private Double longitud;
        private String etiqueta;

        public boolean tieneCoordenadas() {
            return latitud != null && longitud != null;
        }
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Rutas {
        private List<Ruta> rutas = List.of();
    }

    @Getter @Setter @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ActualizacionEntrega {
        private String estado;
        private String fotoUrl;
        private String justificacion;
    }
}
