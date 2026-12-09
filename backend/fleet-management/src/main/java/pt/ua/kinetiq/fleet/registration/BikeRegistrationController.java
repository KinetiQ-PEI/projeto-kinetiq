package pt.ua.kinetiq.fleet.registration;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.kinetiq.fleet.security.AuthenticatedActor;

import java.net.URI;

/**
 * Registo individual das bicicletas (KIQ-58).
 *
 * <ul>
 *   <li>POST  /bikes            regista uma bicicleta (201, fica AVAILABLE)</li>
 *   <li>GET   /bikes/{bikeId}   ficha da bicicleta: dados de registo e estado</li>
 *   <li>PATCH /bikes/{bikeId}   muda o IMEI, o modelo ou o hub</li>
 * </ul>
 * A lista da frota (GET /bikes) está no BikeOverviewController. Quem pede (papel e id) vem do token
 * ({@link AuthenticatedActor}); registar e editar é só para o operador (SecurityConfig e serviço).
 */
@RestController
@RequestMapping("/bikes")
public class BikeRegistrationController {

    private final BikeRegistrationService service;

    public BikeRegistrationController(BikeRegistrationService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<BikeRegistration> register(@Valid @RequestBody RegistrationRequests.RegisterBike request,
                                                     Authentication authentication) {
        AuthenticatedActor actor = AuthenticatedActor.from(authentication);
        BikeRegistration bike = service.register(request, actor.role(), actor.id());
        return ResponseEntity.created(URI.create("/bikes/" + bike.bikeId())).body(bike);
    }

    @GetMapping("/{bikeId}")
    public BikeRegistration get(@PathVariable String bikeId) {
        return service.get(bikeId);
    }

    @PatchMapping("/{bikeId}")
    public BikeRegistration update(@PathVariable String bikeId,
                                   @Valid @RequestBody RegistrationRequests.UpdateBike request,
                                   Authentication authentication) {
        return service.update(bikeId, request, AuthenticatedActor.from(authentication).role());
    }
}
