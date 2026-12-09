package kz.nomadpack.rental.mapper;

import java.util.List;
import kz.nomadpack.common.events.RentalItemRequest;
import kz.nomadpack.rental.domain.Money;
import kz.nomadpack.rental.domain.RentalOrder;
import kz.nomadpack.rental.domain.RentalOrderLine;
import kz.nomadpack.rental.persistence.RentalOrderEntity;
import kz.nomadpack.rental.persistence.RentalOrderLineEntity;
import kz.nomadpack.rental.web.CreateRentalOrderRequest;
import kz.nomadpack.rental.web.RentalOrderResponse;
import kz.nomadpack.rental.web.RentalOrderSummaryResponse;
import org.springframework.stereotype.Component;

@Component
public class RentalMapper {

    public List<RentalOrderLine> fromRequestLines(List<CreateRentalOrderRequest.RentalLineRequest> lines) {
        return lines.stream()
                .map(line -> RentalOrderLine.create(
                        line.gearItemId(),
                        line.gearName(),
                        line.quantity(),
                        Money.of(line.unitPrice())))
                .toList();
    }

    public List<RentalOrderLine> fromEventLines(List<RentalItemRequest> lines) {
        return lines.stream()
                .map(line -> RentalOrderLine.create(
                        line.gearItemId(),
                        line.gearName(),
                        line.quantity(),
                        Money.of(line.unitPrice())))
                .toList();
    }

    public RentalOrderEntity toEntity(RentalOrder order) {
        var entity = new RentalOrderEntity(
                order.getId(),
                order.getExpeditionId(),
                order.getOwnerId(),
                order.getStatus(),
                order.getBudgetLimit().amount(),
                order.getTotalAmount().amount(),
                order.getPaymentToken(),
                order.getPaymentReference(),
                order.getRejectionReason(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
        for (RentalOrderLine line : order.getLines()) {
            entity.addLine(new RentalOrderLineEntity(
                    line.id(),
                    line.gearItemId(),
                    line.gearName(),
                    line.quantity(),
                    line.unitPrice().amount(),
                    line.lineTotal().amount()
            ));
        }
        return entity;
    }

    public RentalOrder toDomain(RentalOrderEntity entity) {
        var lines = entity.getLines().stream()
                .map(l -> new RentalOrderLine(
                        l.getId(),
                        l.getGearItemId(),
                        l.getGearName(),
                        l.getQuantity(),
                        Money.of(l.getUnitPrice()),
                        Money.of(l.getLineTotal())))
                .toList();
        return new RentalOrder(
                entity.getId(),
                entity.getExpeditionId(),
                entity.getOwnerId(),
                entity.getStatus(),
                Money.of(entity.getBudgetLimit()),
                Money.of(entity.getTotalAmount()),
                entity.getPaymentToken(),
                entity.getPaymentReference(),
                entity.getRejectionReason(),
                lines,
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public RentalOrderResponse toResponse(RentalOrderEntity entity) {
        var lineDtos = entity.getLines().stream()
                .map(l -> new RentalOrderResponse.RentalOrderLineResponse(
                        l.getId(),
                        l.getGearItemId(),
                        l.getGearName(),
                        l.getQuantity(),
                        l.getUnitPrice(),
                        l.getLineTotal()))
                .toList();
        return new RentalOrderResponse(
                entity.getId(),
                entity.getExpeditionId(),
                entity.getOwnerId(),
                entity.getStatus(),
                entity.getBudgetLimit(),
                entity.getTotalAmount(),
                entity.getPaymentReference(),
                entity.getRejectionReason(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                lineDtos
        );
    }

    public RentalOrderSummaryResponse toSummary(RentalOrderEntity entity) {
        return new RentalOrderSummaryResponse(
                entity.getId(),
                entity.getExpeditionId(),
                entity.getOwnerId(),
                entity.getStatus(),
                entity.getBudgetLimit(),
                entity.getTotalAmount(),
                entity.getRejectionReason(),
                entity.getCreatedAt()
        );
    }

    public List<RentalItemRequest> toEventItems(RentalOrderEntity entity) {
        return entity.getLines().stream()
                .map(l -> new RentalItemRequest(
                        l.getGearItemId(),
                        l.getGearName(),
                        l.getQuantity(),
                        l.getUnitPrice()))
                .toList();
    }
}
