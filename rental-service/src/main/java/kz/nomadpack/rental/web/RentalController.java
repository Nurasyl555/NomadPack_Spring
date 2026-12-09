package kz.nomadpack.rental.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import kz.nomadpack.rental.application.RentalService;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/rentals")
public class RentalController {

    private final RentalService rentalService;

    public RentalController(RentalService rentalService) {
        this.rentalService = rentalService;
    }

    @GetMapping
    public PagedModel<RentalOrderSummaryResponse> list(
            Authentication auth,
            @Valid @ModelAttribute RentalSearchFilter filter) {
        return rentalService.list(auth, filter);
    }

    @GetMapping("/{id}")
    public RentalOrderResponse getById(Authentication auth, @PathVariable("id") UUID id) {
        return rentalService.getById(auth, id);
    }

    @GetMapping("/by-expedition/{expeditionId}")
    public RentalOrderResponse getByExpedition(Authentication auth, @PathVariable("expeditionId") UUID expeditionId) {
        return rentalService.getByExpeditionId(auth, expeditionId);
    }

    @PostMapping
    public ResponseEntity<RentalOrderResponse> create(
            Authentication auth,
            @Valid @RequestBody CreateRentalOrderRequest request) {
        var created = rentalService.createOrder(auth, request);
        return ResponseEntity.created(URI.create("/api/v1/rentals/" + created.id())).body(created);
    }

    @PostMapping("/{id}/cancel")
    public RentalOrderResponse cancel(Authentication auth, @PathVariable("id") UUID id) {
        return rentalService.cancel(auth, id);
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('GUIDE','ADMIN')")
    public RentalStatsResponse stats() {
        return rentalService.stats();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") UUID id) {
        rentalService.delete(id);
    }
}
