package kz.nomadpack.gear.application;

import kz.nomadpack.gear.domain.GearDetails;
import kz.nomadpack.gear.domain.GearEntity;
import kz.nomadpack.gear.persistence.GearRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.*;
import org.springframework.data.web.PagedModel;

@Service
@Transactional(readOnly = true)
public class GearService {
    private final GearRepository catalog;
    GearService(GearRepository catalog) { this.catalog = catalog; }

    public GearEntity.Item get(long id) { return entity(id).toItem(); }

    private GearEntity entity(long id) {
        return catalog.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Gear item not found"));
    }

    public PagedModel<GearEntity.Item> list(GearSearch filters) {
        var paging = PageRequest.of(filters.page() == null ? 0 : filters.page(),
                filters.size() == null ? 20 : filters.size(), Sort.by("id"));
        return new PagedModel<>(catalog.findAll(filters.specification(), paging).map(GearEntity::toItem));
    }

    @Transactional
    public GearEntity.Item create(GearDetails details) {
        var item = new GearEntity(details);
        return catalog.save(item).toItem();
    }

    @Transactional
    public GearEntity.Item update(long id, GearDetails details) {
        var item = entity(id);
        item.update(details);
        return item.toItem();
    }

    @Transactional
    public void delete(long id) { catalog.delete(entity(id)); }
}
