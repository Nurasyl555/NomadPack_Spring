package kz.nomadpack.rental.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.events.RentalItemRequest;
import kz.nomadpack.rental.domain.RentalNotFoundException;
import kz.nomadpack.rental.domain.RentalStatus;
import kz.nomadpack.rental.mapper.RentalMapper;
import kz.nomadpack.rental.persistence.RentalOrderEntity;
import kz.nomadpack.rental.persistence.RentalOrderLineEntity;
import kz.nomadpack.rental.persistence.RentalOrderRepository;
import kz.nomadpack.rental.web.CreateRentalOrderRequest;
import kz.nomadpack.rental.web.RentalSearchFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class RentalServiceTest {

    @Mock
    private RentalOrderRepository repository;
    @Mock
    private PaymentGateway paymentGateway;
    @Mock
    private RentalEventPublisher publisher;

    private SimpleMeterRegistry meterRegistry;
    private RentalService service;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        service = new RentalService(
                repository,
                new RentalMapper(),
                paymentGateway,
                publisher,
                new RentalMetrics(meterRegistry)
        );
    }

    @Test
    void confirmsOrderPublishesEventAndIncrementsMetric() {
        UUID expeditionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        var event = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(),
                Instant.now(),
                "corr-1",
                expeditionId,
                userId,
                new BigDecimal("10000.00"),
                "tok_ok",
                List.of(new RentalItemRequest(1L, "Палатка", 1, new BigDecimal("6000.00")))
        );

        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.empty());
        when(paymentGateway.authorize(eq(expeditionId), any(), eq("tok_ok")))
                .thenReturn(PaymentGateway.PaymentResult.success("SIM-OK"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = service.processExpeditionConfirm(event);

        assertThat(result.status()).isEqualTo(RentalStatus.CONFIRMED);
        assertThat(result.totalAmount()).isEqualByComparingTo("6000.00");
        verify(publisher).publishConfirmed(any(), eq("corr-1"));
        assertThat(meterRegistry.get("nomadpack.rentals.confirmed").counter().count()).isEqualTo(1.0);
    }

    @Test
    void rejectsWhenOverBudgetWithoutCallingPaymentGateway() {
        UUID expeditionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        var event = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(),
                Instant.now(),
                "corr-2",
                expeditionId,
                userId,
                new BigDecimal("3000.00"),
                "tok_ok",
                List.of(new RentalItemRequest(1L, "Спальник", 1, new BigDecimal("4500.00")))
        );

        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = service.processExpeditionConfirm(event);

        assertThat(result.status()).isEqualTo(RentalStatus.REJECTED);
        assertThat(result.rejectionReason()).isEqualTo("INSUFFICIENT_BUDGET");
        verifyNoInteractions(paymentGateway);
        verify(publisher).publishRejected(expeditionId, "INSUFFICIENT_BUDGET", "corr-2");
        assertThat(meterRegistry.get("nomadpack.rentals.rejected").tag("reason", "INSUFFICIENT_BUDGET").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void idempotentReprocessingDoesNotSaveOrChargeTwice() {
        UUID expeditionId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        var existing = new RentalOrderEntity(
                UUID.randomUUID(), expeditionId, ownerId, RentalStatus.CONFIRMED,
                new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                "tok_ok", "SIM-1", null, Instant.now(), Instant.now()
        );
        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.of(existing));

        var event = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(), Instant.now(), "corr-dup", expeditionId, ownerId,
                new BigDecimal("10000.00"), "tok_ok",
                List.of(new RentalItemRequest(1L, "Спальник", 1, new BigDecimal("5000.00")))
        );

        var result = service.processExpeditionConfirm(event);

        assertThat(result.id()).isEqualTo(existing.getId());
        verifyNoInteractions(paymentGateway, publisher);
        verify(repository, never()).save(any());
    }
    @Test
    void retryAfterRejectionReevaluatesAndPublishesAgain() {
        UUID expeditionId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        var rejected = new RentalOrderEntity(
                UUID.randomUUID(), expeditionId, ownerId, RentalStatus.REJECTED,
                new BigDecimal("1.00"), new BigDecimal("6000.00"),
                "tok_ok", null, "INSUFFICIENT_BUDGET", Instant.now(), Instant.now()
        );
        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.of(rejected));
        when(paymentGateway.authorize(eq(expeditionId), any(), eq("tok_ok")))
                .thenReturn(PaymentGateway.PaymentResult.success("SIM-OK"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var event = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(), Instant.now(), "corr-retry", expeditionId, ownerId,
                new BigDecimal("10000.00"), "tok_ok",
                List.of(new RentalItemRequest(1L, "Палатка", 1, new BigDecimal("6000.00")))
        );

        var result = service.processExpeditionConfirm(event);

        assertThat(result.status()).isEqualTo(RentalStatus.CONFIRMED);
        verify(repository).delete(rejected);
        verify(publisher).publishConfirmed(any(), eq("corr-retry"));
    }

    @Test
    void getByIdDeniesNonOwnerHiker() {
        UUID orderId = UUID.randomUUID();
        UUID realOwner = UUID.randomUUID();
        UUID otherHiker = UUID.randomUUID();
        var entity = new RentalOrderEntity(
                orderId, UUID.randomUUID(), realOwner, RentalStatus.CONFIRMED,
                new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                "tok", "SIM-1", null, Instant.now(), Instant.now()
        );
        when(repository.findWithLinesById(orderId)).thenReturn(Optional.of(entity));

        var auth = new TestingAuthenticationToken(otherHiker.toString(), null, "ROLE_HIKER");
        assertThatThrownBy(() -> service.getById(auth, orderId))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createOrderDeniesReusingForeignExpeditionId() {
        UUID expeditionId = UUID.randomUUID();
        UUID realOwner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        var existing = new RentalOrderEntity(
                UUID.randomUUID(), expeditionId, realOwner, RentalStatus.CONFIRMED,
                new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                "tok", "SIM-1", null, Instant.now(), Instant.now()
        );
        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.of(existing));

        var auth = new TestingAuthenticationToken(stranger.toString(), null, "ROLE_HIKER");
        var request = new CreateRentalOrderRequest(
                expeditionId,
                new BigDecimal("10000.00"),
                "tok_ok",
                List.of(new CreateRentalOrderRequest.RentalLineRequest(1L, "Палатка", 1, new BigDecimal("5000.00")))
        );

        assertThatThrownBy(() -> service.createOrder(auth, request))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(paymentGateway, publisher);
    }

    @Test
    void rejectsOrderWhenPaymentGatewayDeclines() {
        UUID expeditionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        var event = new ExpeditionConfirmRequestedEvent(
                UUID.randomUUID(), Instant.now(), "corr-decline", expeditionId, userId,
                new BigDecimal("20000.00"), "DECLINE_TEST",
                List.of(new RentalItemRequest(1L, "Палатка", 1, new BigDecimal("5800.00")))
        );
        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.empty());
        when(paymentGateway.authorize(eq(expeditionId), any(), eq("DECLINE_TEST")))
                .thenReturn(PaymentGateway.PaymentResult.declined("PAYMENT_DECLINED"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = service.processExpeditionConfirm(event);

        assertThat(result.status()).isEqualTo(RentalStatus.REJECTED);
        assertThat(result.rejectionReason()).isEqualTo("PAYMENT_DECLINED");
        verify(publisher).publishRejected(expeditionId, "PAYMENT_DECLINED", "corr-decline");
        assertThat(meterRegistry.get("nomadpack.rentals.rejected").tag("reason", "PAYMENT_DECLINED").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void cancelConfirmedOrderPublishesRejectionAndIncrementsMetric() {
        UUID orderId = UUID.randomUUID();
        UUID expeditionId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        var entity = new RentalOrderEntity(
                orderId, expeditionId, ownerId, RentalStatus.CONFIRMED,
                new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                "tok_ok", "SIM-1", null, Instant.now(), Instant.now()
        );
        entity.addLine(new RentalOrderLineEntity(
                UUID.randomUUID(), 1L, "Спальник", 1, new BigDecimal("5000.00"), new BigDecimal("5000.00")
        ));
        when(repository.findWithLinesById(orderId)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var auth = new TestingAuthenticationToken(ownerId.toString(), null, "ROLE_HIKER");
        var result = service.cancel(auth, orderId);

        assertThat(result.status()).isEqualTo(RentalStatus.CANCELLED);
        assertThat(result.rejectionReason()).isEqualTo("CANCELLED_BY_OWNER");
        verify(publisher).publishRejected(eq(expeditionId), eq("CANCELLED_BY_OWNER"), any());
        assertThat(meterRegistry.get("nomadpack.rentals.cancelled").counter().count()).isEqualTo(1.0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listScopesHikerAndAllowsGuideToViewAll() {
        UUID hikerId = UUID.randomUUID();
        var filter = new RentalSearchFilter(null, null, null, null, null, null);
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        var hikerPage = service.list(new TestingAuthenticationToken(hikerId.toString(), null, "ROLE_HIKER"), filter);
        var guidePage = service.list(new TestingAuthenticationToken(hikerId.toString(), null, "ROLE_GUIDE"), filter);

        assertThat(hikerPage.getContent()).isEmpty();
        assertThat(guidePage.getContent()).isEmpty();
        verify(repository, times(2)).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void missingOrderThrowsNotFoundAndNullRevenueDefaultsToZero() {
        UUID expeditionId = UUID.randomUUID();
        when(repository.findWithLinesByExpeditionId(expeditionId)).thenReturn(Optional.empty());
        var auth = new TestingAuthenticationToken(UUID.randomUUID().toString(), null, "ROLE_HIKER");

        assertThatThrownBy(() -> service.getByExpeditionId(auth, expeditionId))
                .isInstanceOf(RentalNotFoundException.class);

        when(repository.fetchStats()).thenReturn(new RentalOrderRepository.RentalStatsProjection() {
            @Override public long getTotalOrders() { return 0; }
            @Override public long getConfirmedOrders() { return 0; }
            @Override public long getRejectedOrders() { return 0; }
            @Override public long getCancelledOrders() { return 0; }
            @Override public BigDecimal getTotalConfirmedRevenue() { return null; }
        });

        var stats = service.stats();
        assertThat(stats.totalConfirmedRevenue()).isEqualByComparingTo("0");
    }
}
