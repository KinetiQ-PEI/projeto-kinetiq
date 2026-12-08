package pt.ua.kinetiq.fleet.registration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.kinetiq.fleet.lifecycle.domain.BikeState;
import pt.ua.kinetiq.fleet.lifecycle.service.BikeNotFoundException;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BikeRegistrationController.class)
class BikeRegistrationControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BikeRegistrationService service;

    private static BikeRegistration bike() {
        return new BikeRegistration("MB-2026-042", "KQ-2026-042", "356938035643809", "KinetiQ City",
                "LIBRARY_HUB", BikeState.AVAILABLE, NOW, NOW, "op-1");
    }

    @Test
    void registeringABikeReturns201WithItsLocation() throws Exception {
        when(service.register(any())).thenReturn(bike());

        mvc.perform(post("/bikes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"bikeId": "MB-2026-042", "serialNumber": "KQ-2026-042", "imei": "356938035643809",
                         "model": "KinetiQ City", "homeHub": "LIBRARY_HUB",
                         "actorRole": "FLEET_OPERATOR", "actorId": "op-1"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/bikes/MB-2026-042"))
                .andExpect(jsonPath("$.state").value("AVAILABLE"))
                .andExpect(jsonPath("$.homeHub").value("LIBRARY_HUB"));
    }

    @Test
    void invalidFieldsAreABadRequest() throws Exception {
        mvc.perform(post("/bikes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"bikeId": "bike-42", "serialNumber": "KQ-2026-042", "imei": "123",
                         "model": "KinetiQ City", "actorRole": "FLEET_OPERATOR"}
                        """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void registeringAnExistingBikeIsAConflict() throws Exception {
        when(service.register(any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "exists"));

        mvc.perform(post("/bikes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"bikeId": "MB-2026-042", "serialNumber": "KQ-2026-042", "model": "KinetiQ City",
                         "actorRole": "FLEET_OPERATOR"}
                        """))
                .andExpect(status().isConflict());
    }

    @Test
    void bikeDetails() throws Exception {
        when(service.get("MB-2026-042")).thenReturn(bike());

        mvc.perform(get("/bikes/{id}", "MB-2026-042"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serialNumber").value("KQ-2026-042"))
                .andExpect(jsonPath("$.imei").value("356938035643809"));
    }

    @Test
    void unknownBikeIs404() throws Exception {
        when(service.get("MB-2026-999")).thenThrow(new BikeNotFoundException("MB-2026-999"));

        mvc.perform(get("/bikes/{id}", "MB-2026-999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void editingABike() throws Exception {
        when(service.update(eq("MB-2026-042"), any())).thenReturn(bike());

        mvc.perform(patch("/bikes/{id}", "MB-2026-042").contentType(MediaType.APPLICATION_JSON).content("""
                        {"homeHub": "LIBRARY_HUB", "actorRole": "FLEET_OPERATOR", "actorId": "op-1"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeHub").value("LIBRARY_HUB"));
    }
}
