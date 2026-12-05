package kz.nomadpack.gear;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class WardrobeService {
    record Item(long id, long gearItemId, String name) {}
    private final JdbcTemplate db;

    WardrobeService(JdbcTemplate db) { this.db = db; }

    @Transactional(readOnly = true)
    List<Item> list(UUID owner) {
        return db.query("""
                SELECT w.id, g.id, g.name FROM wardrobe_item w
                JOIN gear_item g ON g.id = w.gear_item_id WHERE w.owner_id = ? ORDER BY w.id
                """, (rs, i) -> new Item(rs.getLong(1), rs.getLong(2), rs.getString(3)), owner);
    }

    Item add(UUID owner, long gearId) {
        var names = db.queryForList("SELECT name FROM gear_item WHERE id = ? FOR KEY SHARE", String.class, gearId);
        if (names.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Gear item not found");
        long id = db.queryForObject("INSERT INTO wardrobe_item(owner_id, gear_item_id) VALUES (?, ?) RETURNING id",
                Long.class, owner, gearId);
        return new Item(id, gearId, names.get(0));
    }

    void remove(UUID owner, long id) {
        if (db.update("DELETE FROM wardrobe_item WHERE id = ? AND owner_id = ?", id, owner) == 1) return;
        if (Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM wardrobe_item WHERE id = ?)", Boolean.class, id)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Wardrobe item belongs to another user");
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Wardrobe item not found");
    }
}
