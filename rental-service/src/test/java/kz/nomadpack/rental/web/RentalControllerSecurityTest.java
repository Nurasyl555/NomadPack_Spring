package kz.nomadpack.rental.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.rental.application.RentalService;
import kz.nomadpack.rental.config.ServiceSecurity;
import kz.nomadpack.rental.config.TokenConfig;
import kz.nomadpack.rental.domain.InvalidRentalStateException;
import kz.nomadpack.rental.domain.RentalNotFoundException;
import kz.nomadpack.rental.domain.RentalStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(RentalController.class)
@ActiveProfiles("test")
@Import({ServiceSecurity.class, TokenConfig.class, ProblemHandler.class})
@TestPropertySource(properties = "JWT_SECRET=test-secret-test-secret-test-secret-123")
class RentalControllerSecurityTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RentalService rentalService;

    private RequestPostProcessor as(UUID userId, String role) {
        return jwt().jwt(j -> j.subject(userId.toString()))
                .authorities(new SimpleGrantedAuthority(role));
    }

    @Test
    void unauthenticatedRequestReturns401ProblemJson() throws Exception {
        mvc.perform(get("/api/v1/rentals"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void hikerCannotViewStatsOrDeleteOrder() throws Exception {
        UUID hiker = UUID.randomUUID();
        mvc.perform(get("/api/v1/rentals/stats").with(as(hiker, "ROLE_HIKER")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mvc.perform(delete("/api/v1/rentals/" + UUID.randomUUID()).with(as(hiker, "ROLE_HIKER")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void guideCanReadStatsAndAdminCanDelete() throws Exception {
        when(rentalService.stats()).thenReturn(new RentalStatsResponse(3, 1, 1, 1, new BigDecimal("14200.00")));

        mvc.perform(get("/api/v1/rentals/stats").with(as(UUID.randomUUID(), "ROLE_GUIDE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedOrders").value(1));

        mvc.perform(delete("/api/v1/rentals/" + UUID.randomUUID()).with(as(UUID.randomUUID(), "ROLE_ADMIN")))
                .andExpect(status().isNoContent());
    }

    @Test
    void createValidOrderReturns201WithLocation() throws Exception {
        UUID orderId = UUID.randomUUID();
        UUID expeditionId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        var response = new RentalOrderResponse(
                orderId, expeditionId, ownerId, RentalStatus.CONFIRMED,
                new BigDecimal("15000.00"), new BigDecimal("8400.00"), "SIM-123", null,
                0L, Instant.now(), Instant.now(), List.of()
        );
        when(rentalService.createOrder(any(), any())).thenReturn(response);

        String body = """
                {
                  "expeditionId": "%s",
                  "budgetLimit": 15000.00,
                  "paymentToken": "tok_ok",
                  "items": [
                    {"gearItemId": 1, "gearName": "Зимний спальник", "quantity": 2, "unitPrice": 4200.00}
                  ]
                }
                """.formatted(expeditionId);

        mvc.perform(post("/api/v1/rentals")
                        .with(as(ownerId, "ROLE_HIKER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/rentals/" + orderId))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void invalidRequestReturns400AndStateConflictReturns409() throws Exception {
        UUID hiker = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        mvc.perform(post("/api/v1/rentals")
                        .with(as(hiker, "ROLE_HIKER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        when(rentalService.cancel(any(), any())).thenThrow(new InvalidRentalStateException("Already cancelled"));
        mvc.perform(post("/api/v1/rentals/" + orderId + "/cancel").with(as(hiker, "ROLE_HIKER")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void ownershipAccessDeniedPropagatesAs403() throws Exception {
        UUID orderId = UUID.randomUUID();
        when(rentalService.getById(any(), any())).thenThrow(new AccessDeniedException("Resource belongs to another user"));

        mvc.perform(get("/api/v1/rentals/" + orderId).with(as(UUID.randomUUID(), "ROLE_HIKER")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void invalidFilterRangeAndMissingOrderReturnProblemJson() throws Exception {
        UUID hiker = UUID.randomUUID();
        UUID expeditionId = UUID.randomUUID();

        mvc.perform(get("/api/v1/rentals?minTotal=5000&maxTotal=1000").with(as(hiker, "ROLE_HIKER")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        when(rentalService.getByExpeditionId(any(), any()))
                .thenThrow(new RentalNotFoundException("Rental order not found for expedition: " + expeditionId));

        mvc.perform(get("/api/v1/rentals/by-expedition/" + expeditionId).with(as(hiker, "ROLE_HIKER")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void guideCannotDeleteOrderAndUnauthenticatedCancelIs401() throws Exception {
        UUID orderId = UUID.randomUUID();

        mvc.perform(delete("/api/v1/rentals/" + orderId).with(as(UUID.randomUUID(), "ROLE_GUIDE")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mvc.perform(post("/api/v1/rentals/" + orderId + "/cancel"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
