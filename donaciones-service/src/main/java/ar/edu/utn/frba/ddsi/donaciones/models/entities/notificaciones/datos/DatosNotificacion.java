package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

/** Interfaz marcadora común de los datos que consumen las estrategias de notificación. Cada
 * evento tiene su propio registro inmutable, que es la clave con la que la fábrica elige la
 * estrategia. */
public sealed interface DatosNotificacion permits
        NotificacionDonacionAsignadaDatos,
        NotificacionEntregaDatos,
        NotificacionEntregaFallidaDatos,
        NotificacionViajeDatos,
        NotificacionRegistroPersonaDatos,
        NotificacionInactividadDatos {
}
