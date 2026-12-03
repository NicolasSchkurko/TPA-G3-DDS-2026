package ar.edu.utn.frba.ddsi.front.utils;

import java.util.List;
import java.util.UUID;

public final class ImagenesDonacion {

    private static final List<String> IMAGENES_STOCK = List.of(
            "/images/donaciones/abrigo.jpg",
            "/images/donaciones/alimentos.jpg",
            "/images/donaciones/conservas.jpg",
            "/images/donaciones/higiene.jpg",
            "/images/donaciones/juguetes.jpg",
            "/images/donaciones/leche.jpg",
            "/images/donaciones/utiles.jpg"
    );

    private ImagenesDonacion() {
    }

    public static String imagenRespaldo(UUID idDonacion) {
        int indice = idDonacion == null ? 0 : Math.floorMod(idDonacion.hashCode(), IMAGENES_STOCK.size());
        return IMAGENES_STOCK.get(indice);
    }
}
