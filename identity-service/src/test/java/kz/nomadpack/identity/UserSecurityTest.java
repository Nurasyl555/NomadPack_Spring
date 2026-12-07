package kz.nomadpack.identity;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(UserController.class)
@Import({ServiceSecurity.class, TokenConfig.class, ProblemHandler.class})
@TestPropertySource(properties = "JWT_SECRET=test-secret-test-secret-test-secret-123")
class UserSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate db;

    private RequestPostProcessor as(UUID id, String role) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority(role));
    }

    @Test
    void noTokenIs401Problem() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void hikerCannotListUsers() throws Exception {
        mvc.perform(get("/api/users").with(as(UUID.randomUUID(), "ROLE_HIKER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void guideCannotChangeRoles() throws Exception {
        mvc.perform(patch("/api/users/" + UUID.randomUUID() + "/role").with(as(UUID.randomUUID(), "ROLE_GUIDE"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void hikerCannotReadAnotherProfile() throws Exception {
        mvc.perform(get("/api/users/" + UUID.randomUUID()).with(as(UUID.randomUUID(), "ROLE_HIKER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotChangeOwnRole() throws Exception {
        UUID admin = UUID.randomUUID();
        mvc.perform(patch("/api/users/" + admin + "/role").with(as(admin, "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_HIKER\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRoleValueIs400() throws Exception {
        mvc.perform(patch("/api/users/" + UUID.randomUUID() + "/role").with(as(UUID.randomUUID(), "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_GOD\"}"))
                .andExpect(status().isBadRequest());
    }
}
