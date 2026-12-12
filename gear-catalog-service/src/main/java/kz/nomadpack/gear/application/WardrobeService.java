package kz.nomadpack.gear.application;

import kz.nomadpack.gear.domain.WardrobeItemEntity;
import kz.nomadpack.gear.persistence.GearRepository;
import kz.nomadpack.gear.persistence.WardrobeRepository;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class WardrobeService {
    public record Item(long id, long gearItemId, String name) {
        static Item from(WardrobeItemEntity entry) {
            var gear = entry.getGear();
            return new Item(entry.getId(), gear.getId(), gear.getName());
        }
    }

    private final WardrobeRepository wardrobe;
    private final GearRepository catalog;

    WardrobeService(WardrobeRepository wardrobe, GearRepository catalog) {
        this.wardrobe = wardrobe;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public List<Item> list(UUID owner) {
        return wardrobe.findByOwnerIdOrderById(owner).stream().map(Item::from).toList();
    }

    public Item add(UUID owner, long gearId) {
        var gear = catalog.findLockedById(gearId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Gear item not found"));
        return Item.from(wardrobe.save(new WardrobeItemEntity(owner, gear)));
    }

    public void remove(UUID owner, long id) {
        if (wardrobe.deleteOwned(id, owner) == 1) return;
        if (wardrobe.existsById(id))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Wardrobe item belongs to another user");
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Wardrobe item not found");
    }
}
