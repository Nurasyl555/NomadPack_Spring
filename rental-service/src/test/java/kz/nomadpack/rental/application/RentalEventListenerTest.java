package kz.nomadpack.rental.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.events.RentalItemRequest;
import kz.nomadpack.common.logging.CorrelationIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RentalEventListenerTest {

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final RentalService rentalService = mock(RentalService.class);
    private final RentalEventListener listener = new RentalEventListener(json, rentalService);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void propagatesCorrelationIdIntoMdcAndClearsInFinally() throws Exception {
        var event = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(),
                Instant.now(),
                "corr-kafka-42",
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("15000.00"),
                "tok_ok",
                List.of(new RentalItemRequest(1L, "Спальник", 1, new BigDecimal("4200.00")))
        );

        when(rentalService.processExpeditionConfirm(any())).thenAnswer(inv -> {
            assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo("corr-kafka-42");
            return null;
        });

        listener.onExpeditionConfirmRequested(json.writeValueAsString(event));

        verify(rentalService).processExpeditionConfirm(any());
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void rejectsMalformedOrIncompletePayloadsForDltRouting() throws Exception {
        assertThatThrownBy(() -> listener.onExpeditionConfirmRequested("{not-json"))
                .isInstanceOf(JsonProcessingException.class);

        var emptyItems = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(),
                Instant.now(),
                "corr-empty",
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("5000.00"),
                "tok_ok",
                List.of()
        );
        assertThatThrownBy(() -> listener.onExpeditionConfirmRequested(json.writeValueAsString(emptyItems)))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(rentalService);
    }
}
