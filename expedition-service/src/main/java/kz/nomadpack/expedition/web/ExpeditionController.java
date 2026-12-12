package kz.nomadpack.expedition.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import kz.nomadpack.expedition.web.ExpeditionDtos.*;
import kz.nomadpack.expedition.application.ExpeditionService;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/expeditions")
class ExpeditionController {
    private final ExpeditionService service;

    ExpeditionController(ExpeditionService service) { this.service = service; }

    @GetMapping
    PagedModel<TripSummary> list(JwtAuthenticationToken auth,
                                 @RequestParam(name = "status", required = false) ExpeditionTrip.Status status,
                                 @RequestParam(name = "season", required = false) ExpeditionTrip.Season season,
                                 @RequestParam(name = "minTemp", required = false) Integer minTemp,
                                 @RequestParam(name = "favorite", required = false) Boolean favorite,
                                 @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
                                 @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(service.list(auth, status, season, minTemp, favorite, page, size));
    }

    @GetMapping("/{id}")
    TripView get(JwtAuthenticationToken auth, @PathVariable("id") UUID id) {
        return service.get(auth, id);
    }

    @PostMapping
    ResponseEntity<TripView> create(JwtAuthenticationToken auth, @Valid @RequestBody TripRequest request) {
        var trip = service.create(auth, request);
        return ResponseEntity.created(URI.create("/api/v1/expeditions/" + trip.id())).body(trip);
    }

    @PutMapping("/{id}")
    TripView update(JwtAuthenticationToken auth, @PathVariable("id") UUID id, @Valid @RequestBody TripRequest request) {
        return service.update(auth, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(JwtAuthenticationToken auth, @PathVariable("id") UUID id) {
        service.delete(auth, id);
    }

    @PatchMapping("/{id}/favorite")
    TripView favorite(JwtAuthenticationToken auth, @PathVariable("id") UUID id) {
        return service.toggleFavorite(auth, id);
    }

    @PostMapping("/{id}/loadout")
    TripView addItem(JwtAuthenticationToken auth, @PathVariable("id") UUID id, @Valid @RequestBody LoadoutRequest request) {
        return service.addItem(auth, auth.getToken().getTokenValue(), id, request);
    }

    @DeleteMapping("/{id}/loadout/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeItem(JwtAuthenticationToken auth, @PathVariable("id") UUID id, @PathVariable("itemId") UUID itemId) {
        service.removeItem(auth, id, itemId);
    }

    @PostMapping("/{id}/confirm")
    @ResponseStatus(HttpStatus.ACCEPTED)
    SurvivalCheck confirm(
            JwtAuthenticationToken auth,
            @PathVariable("id") UUID id,
            @RequestHeader("X-Correlation-Id") String correlationId,
            @Valid @RequestBody ConfirmRequest request
    ) {
        return service.confirm(
                auth,
                id,
                correlationId,
                request.paymentToken()
        );
    }
}
