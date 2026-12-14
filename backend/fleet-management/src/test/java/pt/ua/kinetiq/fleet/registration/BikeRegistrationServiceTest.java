package pt.ua.kinetiq.fleet.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeNotFoundException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.FLEET_OPERATOR;
import static pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole.MAINTENANCE_TECHNICIAN;

class BikeRegistrationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private static final String BIKE = "MB-2026-042";
    private static final String IMEI = "356938035643809";

    private BikeRegistrationRepository bikes;
    private BikeRegistrationService service;

    @BeforeEach
    void setUp() {
        bikes = mock(BikeRegistrationRepository.class);
        service = new BikeRegistrationService(bikes, Clock.fixed(NOW, ZoneOffset.UTC));
        when(bikes.hubId("LIBRARY_HUB")).thenReturn(Optional.of(3));
        when(bikes.hubId("CAMPUS_AVEIRO")).thenReturn(Optional.empty());
    }

    private static RegistrationRequests.RegisterBike register(String imei, String hub) {
        return new RegistrationRequests.RegisterBike(BIKE, "kq-2026-042", imei, " KinetiQ City ", hub);
    }

    private static RegistrationRequests.UpdateBike update(String model, String hub) {
        return new RegistrationRequests.UpdateBike(null, model, hub);
    }

    private static BikeRegistration registered(BikeState state) {
        return new BikeRegistration(BIKE, "KQ-2026-042", IMEI, "KinetiQ City", "LIBRARY_HUB",
                state, NOW, NOW, "op-1");
    }

    private static HttpStatus status(Throwable e) {
        return HttpStatus.valueOf(((ResponseStatusException) e).getStatusCode().value());
    }

    @Test
    void operatorRegistersABike() {
        when(bikes.findById(BIKE)).thenReturn(Optional.of(registered(BikeState.AVAILABLE)));

        BikeRegistration bike = service.register(register(IMEI, "LIBRARY_HUB"), FLEET_OPERATOR, "op-1");

        // O número de série é guardado em maiúsculas e o modelo sem espaços à volta.
        verify(bikes).insert(BIKE, "KQ-2026-042", IMEI, "KinetiQ City", 3, "op-1", NOW);
        assertThat(bike.state()).isEqualTo(BikeState.AVAILABLE);
    }

    @Test
    void imeiAndHubCanBeLeftForLater() {
        when(bikes.findById(BIKE)).thenReturn(Optional.of(registered(BikeState.AVAILABLE)));

        service.register(register(null, null), FLEET_OPERATOR, "op-1");

        verify(bikes).insert(BIKE, "KQ-2026-042", null, "KinetiQ City", null, "op-1", NOW);
    }

    @Test
    void onlyTheOperatorRegistersBikes() {
        assertThatThrownBy(() -> service.register(register(IMEI, "LIBRARY_HUB"), MAINTENANCE_TECHNICIAN, "tech-1"))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.FORBIDDEN));
        verify(bikes, never()).insert(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void aBikeIdCannotBeRegisteredTwice() {
        when(bikes.exists(BIKE)).thenReturn(true);

        assertThatThrownBy(() -> service.register(register(IMEI, "LIBRARY_HUB"), FLEET_OPERATOR, "op-1"))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void aSerialNumberCannotBeRegisteredTwice() {
        when(bikes.serialNumberTaken("KQ-2026-042")).thenReturn(true);

        assertThatThrownBy(() -> service.register(register(IMEI, "LIBRARY_HUB"), FLEET_OPERATOR, "op-1"))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void anImeiBelongsToOneBikeOnly() {
        when(bikes.imeiTaken(IMEI, BIKE)).thenReturn(true);

        assertThatThrownBy(() -> service.register(register(IMEI, "LIBRARY_HUB"), FLEET_OPERATOR, "op-1"))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void twoRegistrationsAtTheSameTimeGiveAConflict() {
        doThrow(new DuplicateKeyException("bikes_pkey")).when(bikes)
                .insert(anyString(), anyString(), any(), anyString(), any(), any(), any());

        assertThatThrownBy(() -> service.register(register(IMEI, "LIBRARY_HUB"), FLEET_OPERATOR, "op-1"))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void theHomeHubMustBeAHub() {
        assertThatThrownBy(() -> service.register(register(IMEI, "CAMPUS_AVEIRO"), FLEET_OPERATOR, "op-1"))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void unknownBikeIsNotFound() {
        when(bikes.findById(BIKE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(BIKE)).isInstanceOf(BikeNotFoundException.class);
    }

    @Test
    void operatorChangesTheHub() {
        when(bikes.findById(BIKE)).thenReturn(Optional.of(registered(BikeState.IN_USE)));

        service.update(BIKE, update(null, "LIBRARY_HUB"), FLEET_OPERATOR);

        verify(bikes).update(BIKE, null, null, 3);
    }

    @Test
    void aRetiredBikeCannotBeEdited() {
        when(bikes.findById(BIKE)).thenReturn(Optional.of(registered(BikeState.RETIRED)));

        assertThatThrownBy(() -> service.update(BIKE, update("New model", null), FLEET_OPERATOR))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.CONFLICT));
        verify(bikes, never()).update(any(), any(), any(), any());
    }

    @Test
    void onlyTheOperatorEditsBikes() {
        assertThatThrownBy(() -> service.update(BIKE, update("New model", null), MAINTENANCE_TECHNICIAN))
                .satisfies(e -> assertThat(status(e)).isEqualTo(HttpStatus.FORBIDDEN));
        verify(bikes, never()).update(any(), any(), any(), any());
    }

    @Test
    void editingAnUnknownBikeIsNotFound() {
        when(bikes.findById(BIKE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(BIKE, update("New model", null), FLEET_OPERATOR))
                .isInstanceOf(BikeNotFoundException.class);
    }
}
