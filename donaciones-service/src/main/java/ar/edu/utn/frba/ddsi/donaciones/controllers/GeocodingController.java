package ar.edu.utn.frba.ddsi.donaciones.controllers;

import ar.edu.utn.frba.ddsi.donaciones.models.scheduler.GeocodingScheduler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Disparo manual del backfill de coordenadas (normalmente corre de noche). */
@RestController
@RequestMapping("/api/geocoding")
public class GeocodingController {

    private final GeocodingScheduler geocodingScheduler;

    public GeocodingController(GeocodingScheduler geocodingScheduler) {
        this.geocodingScheduler = geocodingScheduler;
    }

    @PostMapping("/ejecutar")
    public ResponseEntity<String> ejecutar() {
        // El backfill puede tardar por el rate limit del geocoder: se ejecuta fuera del request.
        Thread.startVirtualThread(geocodingScheduler::geocodificarPendientes);
        return ResponseEntity.accepted()
                .body("Backfill de geocoding encolado.");
    }
}
