package kz.nomadpack.rental.web;

import kz.nomadpack.rental.domain.InvalidRentalRequestException;
import kz.nomadpack.rental.domain.InvalidRentalStateException;
import kz.nomadpack.rental.domain.RentalNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps domain and persistence errors to RFC 7807 ProblemDetail (application/problem+json).
 * AccessDeniedException and generic Exception are intentionally not caught here so
 * Spring Security handles 401/403 responses cleanly.
 */
@RestControllerAdvice
public class ProblemHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(RentalNotFoundException.class)
    ProblemDetail notFound(RentalNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(InvalidRentalRequestException.class)
    ProblemDetail badRequest(InvalidRentalRequestException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({
            InvalidRentalStateException.class,
            ObjectOptimisticLockingFailureException.class,
            DataIntegrityViolationException.class
    })
    ProblemDetail conflict(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }
}
