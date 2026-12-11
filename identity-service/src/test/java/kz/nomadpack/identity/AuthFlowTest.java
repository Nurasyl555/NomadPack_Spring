package kz.nomadpack.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Интеграционный тест: настоящий PostgreSQL (Testcontainers), Flyway-миграции, JWT и Security целиком.
 * Без Docker пропускается (например, при сборке образа), локально нужен запущенный Docker Desktop.
 */
@SpringBootTest(properties = {
        "JWT_SECRET=test-secret-test-secret-test-secret-123",
        "nomadpack.bootstrap-admin.email=admin@test.kz",
        "nomadpack.bootstrap-admin.password=AdminPass123"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AuthFlowTest {
    private static final String PASSWORD = "Password123!";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired MockMvc mvc;
    @MockitoBean PasswordResetNotifier notifier;

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.test";
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private String register(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, password)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private static List<String> rolesIn(String token) {
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        return JsonPath.read(payload, "$.roles");
    }

    @Test
    void registerLoginAndReadOwnProfile() throws Exception {
        String email = uniqueEmail();
        String id = register(email);
        String token = login(email, PASSWORD);

        mvc.perform(get("/api/users/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("ROLE_HIKER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertThat(rolesIn(token)).containsExactly("ROLE_HIKER");

        mvc.perform(put("/api/users/me").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"  Aiya  \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Aiya"));
    }

    @Test
    void duplicateEmailAndBadCredentialsAreRejected() throws Exception {
        String email = uniqueEmail();
        register(email);

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email.toUpperCase(), PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, "Wrong-password-1")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("not-an-email", "short")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", bearer("abc.def.ghi")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void hikerCannotUseAdminEndpointsButAdminCanChangeRoles() throws Exception {
        String hikerEmail = uniqueEmail();
        String hikerId = register(hikerEmail);
        String hiker = login(hikerEmail, PASSWORD);
        String admin = login("admin@test.kz", "AdminPass123");

        mvc.perform(get("/api/users").header("Authorization", bearer(hiker))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/" + UUID.randomUUID()).header("Authorization", bearer(hiker)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/users?page=0&size=5").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page.size").value(5));

        mvc.perform(patch("/api/users/" + hikerId + "/role").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_GUIDE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ROLE_GUIDE"));
        // новая роль попадает в токен только при следующем входе
        assertThat(rolesIn(login(hikerEmail, PASSWORD))).containsExactly("ROLE_GUIDE");

        mvc.perform(patch("/api/users/" + UUID.randomUUID() + "/role").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_GUIDE\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/users/" + hikerId + "/role").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_GOD\"}"))
                .andExpect(status().isBadRequest());

        String adminId = JsonPath.read(mvc.perform(get("/api/users/me").header("Authorization", bearer(admin)))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(patch("/api/users/" + adminId + "/role").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROLE_HIKER\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void forgotAndResetPasswordFlow() throws Exception {
        String email = uniqueEmail();
        register(email);
        String forgot = "{\"email\":\"" + email + "\"}";

        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content(forgot))
                .andExpect(status().isAccepted());
        // повторный запрос в течение минуты письма не создаёт
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content(forgot))
                .andExpect(status().isAccepted());
        var token = ArgumentCaptor.forClass(String.class);
        verify(notifier, times(1)).send(eq(email), token.capture());

        String newPassword = "BrandNew123!";
        String reset = "{\"token\":\"" + token.getValue() + "\",\"newPassword\":\"" + newPassword + "\"}";
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(reset))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(email, PASSWORD)))
                .andExpect(status().isUnauthorized());
        assertThat(login(email, newPassword)).isNotBlank();

        // токен одноразовый
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(reset))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void forgotPasswordDoesNotRevealWhetherTheAccountExists() throws Exception {
        String ghost = uniqueEmail();
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ghost + "\"}"))
                .andExpect(status().isAccepted());
        verify(notifier, never()).send(eq(ghost), any());

        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"not-a-real-token\",\"newPassword\":\"BrandNew123!\"}"))
                .andExpect(status().isBadRequest());
    }
}
