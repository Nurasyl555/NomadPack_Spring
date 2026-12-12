package kz.nomadpack.gear.web;

import kz.nomadpack.gear.application.GearService;
import kz.nomadpack.gear.config.ServiceSecurity;
import kz.nomadpack.gear.domain.GearDetails;
import kz.nomadpack.gear.domain.GearEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GearController.class)
@Import(ServiceSecurity.class)
@ActiveProfiles("test")
class GearControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean GearService service;
    @MockitoBean JwtDecoder decoder;

    private static final String PATH = "/api/v1/gear";
    private final GearDetails tent = new GearDetails("Палатка", "TENT", 2200, -10, BigDecimal.TEN,
            GearDetails.Season.WINTER, GearDetails.WaterproofRating.WATERPROOF, BigDecimal.ONE, 0);

    private String bearer(String role) {
        var token = Jwt.withTokenValue("test-token").header("alg", "HS256")
                .subject("test-user").claim("roles", List.of(role)).build();
        when(decoder.decode("test-token")).thenReturn(token);
        return "Bearer test-token";
    }

    @Test
    void anonymousRequestsRequireJwt() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(tent)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void hikerCannotCreateGear() throws Exception {
        mvc.perform(post(PATH).header("Authorization", bearer("ROLE_HIKER"))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(tent)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void guideCreatesGear() throws Exception {
        when(service.create(tent)).thenReturn(new GearEntity.Item(42, 0, 1, tent));
        mvc.perform(post(PATH).header("Authorization", bearer("ROLE_GUIDE"))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(tent)))
                .andExpect(status().isCreated()).andExpect(header().string("Location", PATH + "/42"))
                .andExpect(jsonPath("$.id").value(42));
        verify(service).create(tent);
    }

    @Test
    void reversedPriceRangeReturnsBadRequest() throws Exception {
        mvc.perform(get(PATH + "?minPrice=2&maxPrice=1").header("Authorization", bearer("ROLE_HIKER")))
                .andExpect(status().isBadRequest());
    }
}
