package pt.ua.kinetiq.fleet.overview;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.util.List;

/**
 * GET /bikes[?state=IN_MAINTENANCE][&zone=LIBRARY_HUB]: lista das bicicletas com estado, bateria,
 * posição, zona e tickets abertos (página Bikes e mapa ao vivo).
 * Um estado que não existe dá 400; uma zona que não existe devolve a lista vazia.
 */
@RestController
public class BikeOverviewController {

    private final BikeOverviewRepository repository;

    public BikeOverviewController(BikeOverviewRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/bikes")
    public List<BikeSummary> list(@RequestParam(required = false) BikeState state,
                                  @RequestParam(required = false) String zone) {
        String zoneCode = zone == null || zone.isBlank() ? null : zone.trim().toUpperCase();
        return repository.findAll(state, zoneCode);
    }
}
