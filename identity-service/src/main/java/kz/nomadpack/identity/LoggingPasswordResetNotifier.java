package kz.nomadpack.identity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Учебная реализация без почтового сервера: пишет ссылку сброса в лог identity-service.
 * Только для разработки и демо: в продакшене токен в логах быть не должен.
 */
@Component
class LoggingPasswordResetNotifier implements PasswordResetNotifier {
    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);
    private final String resetUrl;

    LoggingPasswordResetNotifier(@Value("${nomadpack.password-reset.url:http://localhost:3000/reset-password}") String resetUrl) {
        this.resetUrl = resetUrl;
    }

    @Override
    public void send(String email, String resetToken) {
        log.warn("DEV ONLY: password reset link for {}: {}?token={}", email, resetUrl, resetToken);
    }
}
