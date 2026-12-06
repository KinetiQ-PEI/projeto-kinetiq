package pt.ua.kinetiq.fleet.overview;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;

import java.util.List;
import java.util.Map;

/**
 * Métricas agregadas da frota para o dashboard (KIQ-50, RF09, RF26). Só leitura.
 *
 * <ul>
 *   <li>GET /fleet/summary  bicicletas por estado</li>
 *   <li>GET /fleet/kpis     viagens ativas e duração média</li>
 *   <li>GET /zones          zonas com tipo e limites (mapa)</li>
 *   <li>GET /zones/stats    bicicletas por zona e estado</li>
 * </ul>
 * Os formatos são os dos dados falsos do frontend (frontend/web/src/data/mock/overview.js).
 */
@RestController
public class FleetMetricsController {

    private final FleetMetricsRepository repository;
    private final String fleetName;

    public FleetMetricsController(FleetMetricsRepository repository,
                                  @Value("${kinetiq.fleet.name:Campus Aveiro corporate fleet}") String fleetName) {
        this.repository = repository;
        this.fleetName = fleetName;
    }

    @GetMapping("/fleet/summary")
    public FleetSummary summary() {
        Map<BikeState, Long> byStatus = repository.countByState();
        long registered = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new FleetSummary(fleetName, registered, byStatus);
    }

    @GetMapping("/fleet/kpis")
    public FleetKpis kpis() {
        return repository.kpis();
    }

    @GetMapping("/zones")
    public List<Zone> zones() {
        return repository.zones();
    }

    @GetMapping("/zones/stats")
    public List<ZoneStats> zoneStats() {
        return repository.zoneStats();
    }
}
