package kz.nomadpack.identity;

import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Все ошибки (400, 404, 409 и т.д.) отдаются как RFC 7807 application/problem+json.
 * AccessDeniedException намеренно не перехватывается: 401/403 формирует слой Spring Security.
 */
@RestControllerAdvice
class ProblemHandler extends ResponseEntityExceptionHandler {
}
