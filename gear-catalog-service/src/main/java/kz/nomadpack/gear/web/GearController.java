package kz.nomadpack.gear.web;

import kz.nomadpack.gear.application.GearSearch;
import kz.nomadpack.gear.application.GearService;
import kz.nomadpack.gear.domain.GearDetails;
import kz.nomadpack.gear.domain.GearEntity;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.data.web.PagedModel;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/gear")
class GearController {
    private final GearService service;
    GearController(GearService service) { this.service = service; }

    @GetMapping
    PagedModel<GearEntity.Item> list(@Valid @ModelAttribute GearSearch filters) { return service.list(filters); }

    @GetMapping("/{id}")
    GearEntity.Item get(@PathVariable("id") long id) { return service.get(id); }

    @PostMapping
    @PreAuthorize("hasAnyRole('GUIDE','ADMIN')")
    ResponseEntity<GearEntity.Item> create(@Valid @RequestBody GearDetails details) {
        var item = service.create(details);
        return ResponseEntity.created(URI.create("/api/v1/gear/" + item.id())).body(item);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    GearEntity.Item update(@PathVariable("id") long id, @Valid @RequestBody GearDetails details) {
        return service.update(id, details);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable("id") long id) { service.delete(id); }
}
