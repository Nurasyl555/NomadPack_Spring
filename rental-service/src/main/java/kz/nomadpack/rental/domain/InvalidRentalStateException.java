package kz.nomadpack.rental.domain;

public class InvalidRentalStateException extends RuntimeException {
    public InvalidRentalStateException(String message) {
        super(message);
    }
}
