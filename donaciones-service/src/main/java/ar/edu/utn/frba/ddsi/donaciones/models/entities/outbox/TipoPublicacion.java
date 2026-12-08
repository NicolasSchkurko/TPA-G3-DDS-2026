package ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox;

/** Tipos de mensaje que donaciones publica por Rabbit y que pasan por la outbox. */
public enum TipoPublicacion {
    LOGISTICA_ENTREGA,
    NOTIFICACION
}
