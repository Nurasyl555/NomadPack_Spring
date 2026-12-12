package kz.nomadpack.gear.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class PackedGearListener {
    private final ObjectMapper json;
    private final JdbcTemplate db;

    PackedGearListener(ObjectMapper json, JdbcTemplate db) {
        this.json = json;
        this.db = db;
    }

    @Transactional
    @KafkaListener(topics = RentalConfirmedEvent.TOPIC, groupId = "gear-catalog-packed")
    public void consume(String message) throws JsonProcessingException {
        var payload = json.readTree(message);
        if (!RentalConfirmedEvent.EVENT_TYPE.equals(payload.path("eventType").asText())) return;
        var event = json.treeToValue(payload, RentalConfirmedEvent.class);
        int inserted = db.update("INSERT INTO packed_order VALUES (?, ?) ON CONFLICT DO NOTHING",
                event.rentalOrderId(), event.expeditionId());
        if (inserted == 0) return;

        for (var item : event.reservedItems()) {
            int updated = db.update("""
                    UPDATE gear_item SET available_quantity = available_quantity - ?
                    WHERE id = ? AND available_quantity >= ?
                    """, item.quantity(), item.gearItemId(), item.quantity());
            if (updated != 1) {
                throw new IllegalStateException("Insufficient stock or missing gear " + item.gearItemId());
            }
            db.update("""
                    INSERT INTO packed_gear VALUES (?, ?, ?)
                    ON CONFLICT (rental_order_id, gear_item_id)
                    DO UPDATE SET quantity = packed_gear.quantity + excluded.quantity
                    """, event.rentalOrderId(), item.gearItemId(), item.quantity());
        }
    }
}
