package ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones;

import java.util.Locale;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class NotificacionDTO {
  private String idSolicitud;
  private String medioDeContacto;
  private String direccionDeContacto;
  private String cuerpoMensaje;
  private String asuntoMensaje;
  private String urlMapa;

  public NotificacionDTO(
      String medioDeContacto,
      String direccionDeContacto,
      String cuerpoMensaje,
      String asuntoMensaje
  ) {
    this(UUID.randomUUID().toString(), medioDeContacto, direccionDeContacto, cuerpoMensaje, asuntoMensaje);
  }

  public NotificacionDTO(
      String idSolicitud,
      String medioDeContacto,
      String direccionDeContacto,
      String cuerpoMensaje,
      String asuntoMensaje
  ) {
    this.idSolicitud = idSolicitud != null ? idSolicitud : UUID.randomUUID().toString();
    this.medioDeContacto = normalizarTipo(medioDeContacto);
    this.direccionDeContacto = direccionDeContacto;
    this.cuerpoMensaje = cuerpoMensaje;
    this.asuntoMensaje = asuntoMensaje;
  }

  private static String normalizarTipo(String tipo) {
    if (tipo == null || tipo.isBlank()) {
      return tipo;
    }
    if ("MAIL".equalsIgnoreCase(tipo) || "EMAIL".equalsIgnoreCase(tipo) || "GMAIL".equalsIgnoreCase(tipo)) {
      return "email";
    }
    return tipo.toLowerCase(Locale.ROOT);
  }
}