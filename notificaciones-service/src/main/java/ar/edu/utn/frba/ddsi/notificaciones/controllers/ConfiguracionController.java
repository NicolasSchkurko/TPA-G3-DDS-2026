package ar.edu.utn.frba.ddsi.notificaciones.controllers;

import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ConfiguracionService;
import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ReiniciadorDeServicio;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Configuracion operativa editable desde el admin del front. */
@RestController
@RequestMapping("/api/config")
public class ConfiguracionController {

    private final ConfiguracionService configuracion;
    private final ReiniciadorDeServicio reiniciador;

    public ConfiguracionController(ConfiguracionService configuracion,
                                   ReiniciadorDeServicio reiniciador) {
        this.configuracion = configuracion;
        this.reiniciador = reiniciador;
    }

    /** 202: el servicio sale en segundo plano y Docker lo levanta de nuevo. */
    @PostMapping("/reinicio")
    public ResponseEntity<Void> reiniciar() {
        reiniciador.reiniciar();
        return ResponseEntity.accepted().build();
    }

    @GetMapping
    public List<ConfiguracionService.Valor> listar() {
        return configuracion.listar();
    }

    @PutMapping
    public ResponseEntity<?> guardar(@RequestBody Map<String, String> valores) {
        try {
            configuracion.guardar(valores);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
