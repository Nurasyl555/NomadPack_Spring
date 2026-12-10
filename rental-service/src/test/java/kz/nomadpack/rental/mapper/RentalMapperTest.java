package kz.nomadpack.rental.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.common.events.RentalItemRequest;
import kz.nomadpack.rental.domain.Money;
import kz.nomadpack.rental.domain.RentalOrder;
import kz.nomadpack.rental.domain.RentalStatus;
import kz.nomadpack.rental.web.CreateRentalOrderRequest;
import org.junit.jupiter.api.Test;

class RentalMapperTest {

    private final RentalMapper mapper = new RentalMapper();

    @Test
    void mapsRequestAndEventLinesToEntityDomainAndResponses() {
        var requestLines = mapper.fromRequestLines(List.of(
                new CreateRentalOrderRequest.RentalLineRequest(1L, "Спальник", 2, new BigDecimal("4200.00"))
        ));
        var eventLines = mapper.fromEventLines(List.of(
                new RentalItemRequest(2L, "Палатка", 1, new BigDecimal("5800.00"))
        ));

        assertThat(requestLines).hasSize(1);
        assertThat(requestLines.get(0).lineTotal().amount()).isEqualByComparingTo("8400.00");
        assertThat(eventLines).hasSize(1);
        assertThat(eventLines.get(0).lineTotal().amount()).isEqualByComparingTo("5800.00");

        UUID expeditionId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        var domain = RentalOrder.createConfirmed(
                expeditionId, ownerId, Money.of(new BigDecimal("20000.00")),
                "tok_ok", "SIM-123", requestLines, Instant.parse("2026-12-10T10:00:00Z")
        );

        var entity = mapper.toEntity(domain);
        assertThat(entity.getLines()).hasSize(1);
        assertThat(entity.getTotalAmount()).isEqualByComparingTo("8400.00");

        var roundTrip = mapper.toDomain(entity);
        assertThat(roundTrip.getId()).isEqualTo(domain.getId());
        assertThat(roundTrip.getStatus()).isEqualTo(RentalStatus.CONFIRMED);
        assertThat(roundTrip.getLines()).hasSize(1);

        var response = mapper.toResponse(entity);
        assertThat(response.lines()).hasSize(1);
        assertThat(response.paymentReference()).isEqualTo("SIM-123");

        var summary = mapper.toSummary(entity);
        assertThat(summary.expeditionId()).isEqualTo(expeditionId);
        assertThat(summary.totalAmount()).isEqualByComparingTo("8400.00");

        var eventItems = mapper.toEventItems(entity);
        assertThat(eventItems).containsExactly(
                new RentalItemRequest(1L, "Спальник", 2, new BigDecimal("4200.00"))
        );
    }
}
