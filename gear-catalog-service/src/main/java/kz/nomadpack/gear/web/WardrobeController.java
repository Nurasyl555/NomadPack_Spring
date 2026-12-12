package kz.nomadpack.gear.web;

import kz.nomadpack.gear.application.WardrobeService;

import java.net.URI;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/wardrobe")
class WardrobeController {
    record AddItem(@NotNull @Positive Long gearItemId) {}
    private final WardrobeService wardrobe;
    WardrobeController(WardrobeService wardrobe) { this.wardrobe = wardrobe; }

    @GetMapping
    List<WardrobeService.Item> list(@AuthenticationPrincipal Jwt user) {
        return wardrobe.list(UUID.fromString(user.getSubject()));
    }

    @PostMapping
    ResponseEntity<WardrobeService.Item> add(@AuthenticationPrincipal Jwt user, @Valid @RequestBody AddItem input) {
        var item = wardrobe.add(UUID.fromString(user.getSubject()), input.gearItemId());
        return ResponseEntity.created(URI.create("/api/v1/wardrobe/" + item.id())).body(item);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt user, @PathVariable("id") long id) {
        wardrobe.remove(UUID.fromString(user.getSubject()), id);
    }
}
