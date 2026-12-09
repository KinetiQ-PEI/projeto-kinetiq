package pt.ua.kinetiq.fleet.registration;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeNotFoundException;

import java.time.Clock;
import java.util.Locale;

/**
 * Registo individual das bicicletas (KIQ-58, RF05).
 *
 * <p>Regras:
 * <ul>
 *   <li>Só o operador da frota regista e edita bicicletas.</li>
 *   <li>Uma bicicleta nova entra como AVAILABLE. A partir daí o estado só muda pelas transições.</li>
 *   <li>O id, o número de série e o IMEI são únicos. O número de série não muda depois do registo.</li>
 *   <li>O hub tem de ser uma zona HUB.</li>
 *   <li>Uma bicicleta retirada já não se edita.</li>
 * </ul>
 */
@Service
public class BikeRegistrationService {

    private final BikeRegistrationRepository bikes;
    private final Clock clock;

    public BikeRegistrationService(BikeRegistrationRepository bikes, Clock clock) {
        this.bikes = bikes;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BikeRegistration get(String bikeId) {
        return bikes.findById(bikeId).orElseThrow(() -> new BikeNotFoundException(bikeId));
    }

    @Transactional
    public BikeRegistration register(RegistrationRequests.RegisterBike request, ActorRole role, String actorId) {
        requireOperator(role);
        String serial = request.serialNumber().toUpperCase(Locale.ROOT);

        if (bikes.exists(request.bikeId())) {
            throw conflict("Bike " + request.bikeId() + " is already registered");
        }
        if (bikes.serialNumberTaken(serial)) {
            throw conflict("Serial number " + serial + " is already registered");
        }
        if (request.imei() != null && bikes.imeiTaken(request.imei(), request.bikeId())) {
            throw conflict("IMEI " + request.imei() + " is already in use by another bike");
        }
        Integer hub = hubId(request.homeHub());

        try {
            bikes.insert(request.bikeId(), serial, request.imei(), request.model().strip(), hub,
                    actorId, clock.instant());
        } catch (DuplicateKeyException e) {
            // Dois registos iguais ao mesmo tempo: o segundo bate na restrição UNIQUE da base de dados.
            throw conflict("Bike " + request.bikeId() + ", its serial number or its IMEI is already registered");
        }
        return get(request.bikeId());
    }

    @Transactional
    public BikeRegistration update(String bikeId, RegistrationRequests.UpdateBike request, ActorRole role) {
        requireOperator(role);
        BikeRegistration current = get(bikeId);
        if (current.state() == BikeState.RETIRED) {
            throw conflict("Bike " + bikeId + " is retired and can no longer be edited");
        }
        if (request.imei() != null && bikes.imeiTaken(request.imei(), bikeId)) {
            throw conflict("IMEI " + request.imei() + " is already in use by another bike");
        }
        Integer hub = hubId(request.homeHub());
        String model = request.model() == null ? null : request.model().strip();

        try {
            bikes.update(bikeId, request.imei(), model, hub);
        } catch (DuplicateKeyException e) {
            throw conflict("IMEI " + request.imei() + " is already in use by another bike");
        }
        return get(bikeId);
    }

    private Integer hubId(String zoneCode) {
        if (zoneCode == null) {
            return null;
        }
        return bikes.hubId(zoneCode).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Zone " + zoneCode + " does not exist or is not a hub"));
    }

    private static void requireOperator(ActorRole role) {
        if (role != ActorRole.FLEET_OPERATOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a fleet operator can register or edit bikes");
        }
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
