package pt.ua.kinetiq.fleet.lifecycle.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeLifecycleStateMachine;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.domain.InvalidTransitionException;
import pt.ua.kinetiq.fleet.lifecycle.domain.LifecycleEvent;
import pt.ua.kinetiq.fleet.lifecycle.persistence.Bike;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeLifecycleService;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeNotFoundException;
import pt.ua.kinetiq.fleet.security.SecurityConfig;
import pt.ua.kinetiq.fleet.security.TestJwt;
import static org.mockito.Mockito.doAnswer;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BikeLifecycleController.class)
@Import({SecurityConfig.class, BikeLifecycleControllerTest.HealthProbe.class})
class BikeLifecycleControllerTest {

    // @WebMvcTest não carrega o Actuator; estas rotas verificam as regras de segurança dos mesmos caminhos.
    @RestController
    static class HealthProbe {
        @GetMapping("/actuator/health")
        Map<String, String> health() {
            return Map.of("status", "UP");
        }

        @GetMapping("/actuator/prometheus")
        String prometheus() {
            return "kinetiq_test 1";
        }
    }

    private static final String BIKE = "MB-2026-042";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BikeLifecycleService service;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final BikeLifecycleStateMachine fsm = new BikeLifecycleStateMachine();

    private static Bike availableBike() {
        return new Bike(BIKE, Instant.parse("2026-11-22T10:00:00Z"));
    }

        /**
     * O serviço simulado usa a máquina de estados verdadeira, com o papel que o controller lhe passa.
     * Usa doAnswer(...).when(...) para poder ser chamado mais do que uma vez no mesmo teste: com
     * when(service.applyEvent(...)) a segunda chamada corria a resposta anterior com argumentos null.
     */
    private void serviceAppliesRealStateMachine(Bike bike) {
        doAnswer(invocation -> {
            LifecycleEvent event = invocation.getArgument(1);
            ActorRole role = invocation.getArgument(2);
            bike.changeState(fsm.next(bike.getState(), event, role), Instant.parse("2026-11-22T10:05:00Z"));
            return bike;
        }).when(service).applyEvent(eq(BIKE), any(), any(), any(), any());
        doAnswer(invocation -> fsm.allowedEvents(invocation.getArgument(0), invocation.<ActorRole>getArgument(1)))
                .when(service).allowedEvents(any(), any());
    }

    // ---------- Autenticação ----------

    @Test
    void healthRouteDoesNotRequireToken() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void prometheusRouteDoesNotRequireToken() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk());
    }

    @Test
    void requestWithoutTokenReturns401() throws Exception {
        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "RETIRE"}
                                """))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/bikes/{id}/state", BIKE))
                .andExpect(status().isUnauthorized());

        verify(service, never()).applyEvent(any(), any(), any(), any(), any());
    }

    @Test
    void tokenWithoutKinetiqRoleReturns403() throws Exception {
        mvc.perform(get("/bikes/{id}/state", BIKE).with(TestJwt.withRealmRoles("someone", "offline_access")))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenWithTwoKinetiqRolesReturns403() throws Exception {
        mvc.perform(get("/bikes/{id}/state", BIKE)
                        .with(TestJwt.withRealmRoles("someone", "RIDER", "offline_access", "FLEET_OPERATOR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Token must carry exactly one KinetiQ role"))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("RIDER", "FLEET_OPERATOR")));
    }

    // ---------- Critérios de aceitação da KIQ-70 ----------

    @Test
    void technicianCannotRetireAvailableBike() throws Exception {
        serviceAppliesRealStateMachine(availableBike());

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.MAINTENANCE_TECHNICIAN, "tech-uuid"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "RETIRE"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.role").value("MAINTENANCE_TECHNICIAN"));
    }

    @Test
    void operatorCanRetireAvailableBike() throws Exception {
        serviceAppliesRealStateMachine(availableBike());

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.FLEET_OPERATOR, "operator-uuid"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "RETIRE", "reason": "Frame cracked"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("RETIRED"))
                .andExpect(jsonPath("$.allowedEvents.length()").value(0));

        verify(service).applyEvent(BIKE, LifecycleEvent.RETIRE, ActorRole.FLEET_OPERATOR,
                "operator-uuid", "Frame cracked");
    }

    @Test
    void roleAndIdInTheBodyAreIgnored() throws Exception {
        serviceAppliesRealStateMachine(availableBike());

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.MAINTENANCE_TECHNICIAN, "tech-uuid"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "RETIRE", "actorRole": "FLEET_OPERATOR", "actorId": "op-01"}
                                """))
                .andExpect(status().isForbidden());

        verify(service).applyEvent(BIKE, LifecycleEvent.RETIRE, ActorRole.MAINTENANCE_TECHNICIAN,
                "tech-uuid", null);
    }

    @Test
    void technicianCanRepairOrRetireBikeInMaintenance() throws Exception {
        Bike repaired = availableBike();
        repaired.changeState(BikeState.IN_MAINTENANCE, Instant.parse("2026-11-22T09:00:00Z"));
        serviceAppliesRealStateMachine(repaired);

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.MAINTENANCE_TECHNICIAN, "tech-uuid"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "COMPLETE_REPAIR", "reason": "Brakes replaced"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("AVAILABLE"));

        Bike broken = availableBike();
        broken.changeState(BikeState.IN_MAINTENANCE, Instant.parse("2026-11-22T09:00:00Z"));
        serviceAppliesRealStateMachine(broken);

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.MAINTENANCE_TECHNICIAN, "tech-uuid"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "RETIRE", "reason": "Frame cannot be repaired"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("RETIRED"));
    }

    // ---------- Quem pode ler ----------

    @Test
    void riderCanSeeTheStateOfABike() throws Exception {
        when(service.getBike(BIKE)).thenReturn(availableBike());
        when(service.allowedEvents(BikeState.AVAILABLE, ActorRole.RIDER))
                .thenReturn(EnumSet.of(LifecycleEvent.START_TRIP));

        mvc.perform(get("/bikes/{id}/state", BIKE).with(TestJwt.as(ActorRole.RIDER, "rider-17")))
                .andExpect(status().isOk());
    }

    @Test
    void riderCannotSeeTheHistoryOfABike() throws Exception {
        mvc.perform(get("/bikes/{id}/transitions", BIKE).with(TestJwt.as(ActorRole.RIDER, "rider-17")))
                .andExpect(status().isForbidden());

        verify(service, never()).getHistory(any());
    }

    @Test
    void staffCanSeeTheHistoryOfABike() throws Exception {
        when(service.getHistory(BIKE)).thenReturn(List.of());

        for (ActorRole role : List.of(ActorRole.FLEET_OPERATOR, ActorRole.MAINTENANCE_TECHNICIAN,
                ActorRole.FLEET_ANALYST)) {
            mvc.perform(get("/bikes/{id}/transitions", BIKE).with(TestJwt.as(role, "staff-uuid")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }
    }

    // ---------- Comportamento que já existia ----------

    @Test
    void getStateUsesTheRoleFromTheToken() throws Exception {
        when(service.getBike(BIKE)).thenReturn(availableBike());
        when(service.allowedEvents(BikeState.AVAILABLE, ActorRole.RIDER))
                .thenReturn(fsm.allowedEvents(BikeState.AVAILABLE, ActorRole.RIDER));

        mvc.perform(get("/bikes/{id}/state", BIKE).with(TestJwt.as(ActorRole.RIDER, "rider-17")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bikeId").value(BIKE))
                .andExpect(jsonPath("$.state").value("AVAILABLE"))
                .andExpect(jsonPath("$.allowedEvents.length()").value(1))
                .andExpect(jsonPath("$.allowedEvents[0]").value("START_TRIP"));
    }

    @Test
    void validTransitionReturnsNewState() throws Exception {
        Bike bike = availableBike();
        bike.changeState(BikeState.IN_USE, Instant.parse("2026-11-22T10:05:00Z"));
        when(service.applyEvent(eq(BIKE), eq(LifecycleEvent.START_TRIP), eq(ActorRole.RIDER), eq("rider-17"), any()))
                .thenReturn(bike);
        when(service.allowedEvents(BikeState.IN_USE, ActorRole.RIDER))
                .thenReturn(EnumSet.of(LifecycleEvent.END_TRIP));

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.RIDER, "rider-17"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "START_TRIP"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_USE"))
                .andExpect(jsonPath("$.allowedEvents[0]").value("END_TRIP"));
    }

    @Test
    void invalidTransitionReturns409WithAllowedEvents() throws Exception {
        when(service.applyEvent(eq(BIKE), eq(LifecycleEvent.START_TRIP), any(), any(), any()))
                .thenThrow(new InvalidTransitionException(BikeState.IN_MAINTENANCE, LifecycleEvent.START_TRIP,
                        fsm.allowedEvents(BikeState.IN_MAINTENANCE)));

        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.RIDER, "rider-17"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "START_TRIP"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid state transition"))
                .andExpect(jsonPath("$.currentState").value("IN_MAINTENANCE"))
                .andExpect(jsonPath("$.allowedEvents.length()").value(2));
    }

    @Test
    void unknownBikeReturns404() throws Exception {
        when(service.getBike("MB-2026-999")).thenThrow(new BikeNotFoundException("MB-2026-999"));

        mvc.perform(get("/bikes/{id}/state", "MB-2026-999").with(TestJwt.as(ActorRole.RIDER, "rider-17")))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingEventReturns400() throws Exception {
        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.RIDER, "rider-17"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "no event"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownEventNameReturns400() throws Exception {
        mvc.perform(post("/bikes/{id}/transitions", BIKE)
                        .with(TestJwt.as(ActorRole.RIDER, "rider-17"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"event": "FLY_AWAY"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
