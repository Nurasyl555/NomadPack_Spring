package kz.nomadpack.rental.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateRentalOrderRequest(
        @NotNull UUID expeditionId,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal budgetLimit,
        @Size(max = 120) String paymentToken,
        @NotEmpty @Valid List<RentalLineRequest> items
) {
    public record RentalLineRequest(
            @NotNull @Positive Long gearItemId,
            @NotBlank @Size(max = 160) String gearName,
            @Min(1) @Max(100) int quantity,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal unitPrice
    ) {}
}
