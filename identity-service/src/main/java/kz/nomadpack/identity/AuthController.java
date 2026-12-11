package kz.nomadpack.identity;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/auth", "/api/v1/auth"})
class AuthController {
    record Credentials(String email, String password) {}

    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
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
}
