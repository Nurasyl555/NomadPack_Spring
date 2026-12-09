package kz.nomadpack.rental.domain;

public class InvalidRentalRequestException extends RuntimeException {
    public InvalidRentalRequestException(String message) {
        super(message);
    }
}
