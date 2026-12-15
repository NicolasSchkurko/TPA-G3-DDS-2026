package ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones;

public enum Estado {
    PENDIENTE_INGRESO,
    EN_DEPOSITO,
    PENDIENTE_ASIGNACION,
    ASIGNADO,
    LISTA_PARA_ENTREGAR,
    EN_TRASLADO,
    ENTREGADO,
    ENTREGA_FALLIDA,
    VENCIDO
}
