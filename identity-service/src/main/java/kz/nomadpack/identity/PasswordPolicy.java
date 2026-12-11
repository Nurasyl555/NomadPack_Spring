package kz.nomadpack.identity;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Единые правила для email и пароля (регистрация, вход, сброс пароля). */
final class PasswordPolicy {
    private PasswordPolicy() {}

    /** Возвращает email без пробелов в нижнем регистре или бросает 400. */
    static String email(String email) {
        String normalized = email == null ? "" : email.trim();
        if (!normalized.matches("[^@ ]+@[^@ ]+")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return normalized.toLowerCase(Locale.ROOT);
    }

    /** Пароль 8+ символов и не длиннее 72 байт (предел BCrypt). */
    static void password(String password) {
        if (password == null || password.length() < 8 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
