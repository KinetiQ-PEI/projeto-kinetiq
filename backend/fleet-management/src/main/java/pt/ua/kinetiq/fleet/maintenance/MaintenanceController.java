package pt.ua.kinetiq.fleet.maintenance;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.security.AuthenticatedActor;

import java.util.List;
import java.util.UUID;

/**
 * Alertas e tickets de manutenção (KIQ-69). Caminhos da tabela do frontend/web/README.md.
 *
 * <ul>
 *   <li>GET  /alerts?status=open                   alertas em aberto, com o campo handling</li>
 *   <li>POST /alerts/{alertId}/acknowledge         marcar como visto</li>
 *   <li>GET  /maintenance-tickets[?status=]        fila de tickets</li>
 *   <li>GET  /maintenance-tickets/{id}             um ticket</li>
 *   <li>POST /maintenance-tickets                  abrir ticket (a partir de um alerta ou à mão)</li>
 *   <li>POST /maintenance-tickets/{id}/claim       técnico aceita</li>
 *   <li>POST /maintenance-tickets/{id}/resolve     técnico resolve (REPAIRED / RETIRED)</li>
 *   <li>POST /bikes/{bikeId}/breakdown             rider reporta avaria</li>
 * </ul>
 * Quem pede (papel e id) vem do token do Keycloak, ver {@link AuthenticatedActor}.
 */
@RestController
public class MaintenanceController {

    private final MaintenanceService service;

    public MaintenanceController(MaintenanceService service) {
        this.service = service;
    }

    @GetMapping("/alerts")
    public List<FleetAlert> alerts(@RequestParam(defaultValue = "open") String status) {
        if (!"open".equalsIgnoreCase(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only status=open is supported");
        }
        return service.openAlerts();
    }

    @PostMapping("/alerts/{alertId}/acknowledge")
    public FleetAlert acknowledge(@PathVariable UUID alertId) {
        return service.acknowledge(alertId);
    }

    @GetMapping("/maintenance-tickets")
    public List<MaintenanceTicket> tickets(@RequestParam(required = false) TicketStatus status) {
        return service.tickets(status);
    }

    @GetMapping("/maintenance-tickets/{ticketId}")
    public MaintenanceTicket ticket(@PathVariable UUID ticketId) {
        return service.ticket(ticketId);
    }

    @PostMapping("/maintenance-tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceTicket open(@Valid @RequestBody MaintenanceRequests.OpenTicket request,
                                  Authentication authentication) {
        AuthenticatedActor actor = AuthenticatedActor.from(authentication);
        return service.open(request.bikeId(), request.alertId(), request.reason(), actor.role(), actor.id());
    }

    @PostMapping("/maintenance-tickets/{ticketId}/claim")
    public MaintenanceTicket claim(@PathVariable UUID ticketId, Authentication authentication) {
        AuthenticatedActor actor = AuthenticatedActor.from(authentication);
        return service.claim(ticketId, actor.role(), actor.id());
    }

    @PostMapping("/maintenance-tickets/{ticketId}/resolve")
    public MaintenanceTicket resolve(@PathVariable UUID ticketId,
                                     @Valid @RequestBody MaintenanceRequests.Resolve request,
                                     Authentication authentication) {
        AuthenticatedActor actor = AuthenticatedActor.from(authentication);
        return service.resolve(ticketId, actor.role(), actor.id(), request.resolution(), request.notes());
    }

    @PostMapping("/bikes/{bikeId}/breakdown")
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceTicket breakdown(@PathVariable String bikeId,
                                       @Valid @RequestBody MaintenanceRequests.Breakdown request,
                                       Authentication authentication) {
        AuthenticatedActor actor = AuthenticatedActor.from(authentication);
        return service.reportBreakdown(bikeId, actor.id(), request.reason());
    }
}
