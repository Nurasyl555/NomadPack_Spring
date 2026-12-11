package kz.nomadpack.gear.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"JWT_SECRET=integration-test-only-32-character-secret",
        "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
class WardrobeOwnershipTest {
    @Container @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private RequestPostProcessor tourist() {
        return jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_HIKER"));
    }

    @Test
    void onlyOwnerCanSeeAndDeleteWardrobeEntry() throws Exception {
        var owner = tourist();
        var visitor = tourist();
        String path = "/api/v1/wardrobe";
        var created = mvc.perform(post(path).with(owner).contentType("application/json")
                        .content("{\"gearItemId\":1}"))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long id = json.readTree(created.getContentAsString()).get("id").asLong();

        mvc.perform(get(path).with(visitor)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(delete(path + "/" + id).with(visitor)).andExpect(status().isForbidden());
        mvc.perform(get(path).with(owner)).andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].gearItemId").value(1));
        mvc.perform(delete(path + "/" + id).with(owner)).andExpect(status().isNoContent());
        mvc.perform(delete(path + "/" + id).with(owner)).andExpect(status().isNotFound());
    }
}
