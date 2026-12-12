package kz.nomadpack.expedition.web;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import kz.nomadpack.expedition.application.ExpeditionService;
import kz.nomadpack.expedition.config.ServiceSecurity;
import kz.nomadpack.expedition.config.TokenConfig;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.web.ExpeditionDtos.SurvivalCheck;
import kz.nomadpack.expedition.web.ExpeditionDtos.TripView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@WebMvcTest(ExpeditionController.class)
@Import({ServiceSecurity.class, TokenConfig.class, ExpeditionErrors.class})
@TestPropertySource(properties = "JWT_SECRET=test-secret-test-secret-test-secret-123")
class ExpeditionControllerSecurityTest {

    private static final String VALID_TRIP = """
            {"name":"Test","destination":"BAO","season":"WINTER",
             "minTemperatureC":-10,"maxWeightGrams":15000,"budget":1000}""";

    @Autowired MockMvc mvc;
    @MockitoBean
    ExpeditionService service;

    private RequestPostProcessor as(UUID userId, String role) {
        return jwt().jwt(j -> j.subject(userId.toString())).authorities(new SimpleGrantedAuthority(role));
    }

    @Test
    void noTokenReturns401ProblemJson() throws Exception {
        mvc.perform(get("/api/v1/expeditions"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void foreignTripReturns403ProblemJson() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.get(any(), eq(id))).thenThrow(new AccessDeniedException("not yours"));
        mvc.perform(get("/api/v1/expeditions/" + id).with(as(UUID.randomUUID(), "ROLE_HIKER")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void guideCanListExpeditions() throws Exception {
        when(service.list(any(), any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(Page.empty());
        mvc.perform(get("/api/v1/expeditions").with(as(UUID.randomUUID(), "ROLE_GUIDE")))
                .andExpect(status().isOk());
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        UUID id = UUID.randomUUID();
        var view = new TripView(id, UUID.randomUUID(), "Test", "BAO", ExpeditionTrip.Season.WINTER, -10,
                15_000, BigDecimal.TEN, ExpeditionTrip.Status.DRAFT, false, 0, 0L, List.of());
        when(service.create(any(), any())).thenReturn(view);
        mvc.perform(post("/api/v1/expeditions").with(as(UUID.randomUUID(), "ROLE_HIKER"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TRIP))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/expeditions/" + id));
    }

    @Test
    void invalidBodyReturns400() throws Exception {
        mvc.perform(post("/api/v1/expeditions").with(as(UUID.randomUUID(), "ROLE_HIKER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void confirmReturns202() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.confirm(any(), eq(id), eq("corr"), eq("tok")))
                .thenReturn(new SurvivalCheck(true, 0, 15_000, List.of()));
        mvc.perform(post("/api/v1/expeditions/" + id + "/confirm").with(as(UUID.randomUUID(), "ROLE_HIKER"))
                        .header("X-Correlation-Id", "corr")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paymentToken\":\"tok\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void failedSurvivalCheckReturns422() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.confirm(any(), eq(id), any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "no tent"));
        mvc.perform(post("/api/v1/expeditions/" + id + "/confirm").with(as(UUID.randomUUID(), "ROLE_HIKER"))
                        .header("X-Correlation-Id", "corr")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paymentToken\":\"tok\"}"))
                .andExpect(status().isUnprocessableEntity());
    }
}