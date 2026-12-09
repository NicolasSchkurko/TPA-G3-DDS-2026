package ar.edu.utn.frba.ddsi.donaciones.clients;

/** Falla de infraestructura al hablar con Georef (timeout, 5xx, DNS, etc.). */
public class GeorefException extends RuntimeException {

    public GeorefException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
