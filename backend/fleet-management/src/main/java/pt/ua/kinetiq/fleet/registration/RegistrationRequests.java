package pt.ua.kinetiq.fleet.registration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
/**
 * Corpos dos pedidos de registo. Quem pede (papel e id) vem do token do Keycloak, não do corpo
 * (ver AuthenticatedActor); um {@code actorRole} no corpo é ignorado.
 */
public final class RegistrationRequests {

    static final String BIKE_ID = "^MB-[0-9]{4}-[0-9]{3}$";
    static final String SERIAL = "^[A-Za-z0-9-]{4,32}$";
    static final String IMEI = "^[0-9]{15}$";
    static final String ZONE_CODE = "^[A-Z][A-Z0-9_]*$";

    private RegistrationRequests() {
    }

    /** POST /bikes. O IMEI e o hub podem ficar para depois (PATCH). */
    public record RegisterBike(
            @NotNull @Pattern(regexp = BIKE_ID) String bikeId,
            @NotNull @Pattern(regexp = SERIAL) String serialNumber,
            @Pattern(regexp = IMEI) String imei,
            @NotBlank @Size(max = 64) String model,
            @Pattern(regexp = ZONE_CODE) String homeHub
    ) {
    }

    /** PATCH /bikes/{bikeId}. Só muda os campos que vêm preenchidos. O número de série não muda. */
    public record UpdateBike(
            @Pattern(regexp = IMEI) String imei,
            @Size(min = 1, max = 64) String model,
            @Pattern(regexp = ZONE_CODE) String homeHub
    ) {
    }
}
