package kz.nomadpack.identity;

/** Доставка токена сброса пользователю. Для продакшена заменить реализацией с отправкой письма (SMTP). */
interface PasswordResetNotifier {
    void send(String email, String resetToken);
}
