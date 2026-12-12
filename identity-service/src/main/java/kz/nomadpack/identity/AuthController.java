package kz.nomadpack.identity;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/auth", "/api/v1/auth"})
class AuthController {
    record Credentials(String email, String password) {}
    record ForgotPassword(String email) {}
    record ResetPassword(String token, String newPassword) {}

    private final AuthService auth;
    private final PasswordResetService passwordReset;

    AuthController(AuthService auth, PasswordResetService passwordReset) {
        this.auth = auth;
        this.passwordReset = passwordReset;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> register(@RequestBody Credentials input) {
        return Map.of("id", auth.register(input.email(), input.password()));
    }

    @PostMapping("/login")
    Map<String, String> login(@RequestBody Credentials input) {
        return Map.of("accessToken", auth.login(input.email(), input.password()));
    }

    /** Всегда 202 для корректного email, существует аккаунт или нет. */
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> forgotPassword(@RequestBody ForgotPassword input) {
        passwordReset.requestReset(input.email());
        return Map.of("message", "If an account with this email exists, a reset link has been sent");
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@RequestBody ResetPassword input) {
        passwordReset.reset(input.token(), input.newPassword());
    }
}
