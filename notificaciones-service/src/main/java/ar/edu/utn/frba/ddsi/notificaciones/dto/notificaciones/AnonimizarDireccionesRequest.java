package ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Direcciones de contacto cuyas notificaciones quedan anonimizadas (baja de usuario). */
public record AnonimizarDireccionesRequest(@NotEmpty List<String> direcciones) {
}
