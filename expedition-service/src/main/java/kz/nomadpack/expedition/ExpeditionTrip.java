package kz.nomadpack.expedition;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "expedition_trip")
class ExpeditionTrip {
    enum Season { WINTER, SUMMER, EXTREME, ALL_SEASON }

    enum Status { DRAFT, PENDING_PROVISIONING, READY_FOR_EXPEDITION, PACKING_FAILED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;
    private String name;
    private String destination;
    @Enumerated(EnumType.STRING)
    private Season season;
    @Column(name = "min_temperature_c")
    private int minTemperatureC;
    @Column(name = "max_weight_grams")
    private int maxWeightGrams;
    private BigDecimal budget;
    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;
    private boolean favorite;
    @Version
    private long version;
    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "trip", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LoadoutItem> loadout = new ArrayList<>();

    protected ExpeditionTrip() {}

    ExpeditionTrip(UUID ownerId, ExpeditionDtos.TripRequest request) {
        this.ownerId = ownerId;
        update(request);
    }

    void update(ExpeditionDtos.TripRequest r) {
        name = r.name().trim();
        destination = r.destination().trim();
        season = r.season();
        minTemperatureC = r.minTemperatureC();
        maxWeightGrams = r.maxWeightGrams();
        budget = r.budget();
    }
    boolean survivalReady() {
        boolean sleepingBag = loadout.stream().anyMatch(i ->
                i.getCategory() != null && i.getCategory().equalsIgnoreCase("SLEEPING_BAG")
                        && i.getMinTemperatureC() <= minTemperatureC);
        boolean tent = loadout.stream().anyMatch(i ->
                i.getCategory() != null && i.getCategory().equalsIgnoreCase("TENT")
                        && i.getMinTemperatureC() <= minTemperatureC);
        return sleepingBag && tent;
    }

    void confirmPending() { status = Status.PENDING_PROVISIONING; }
    void markReady() { status = Status.READY_FOR_EXPEDITION; }
    void markPackingFailed() { status = Status.PACKING_FAILED; }
    int totalWeightGrams() {
        return loadout.stream().mapToInt(i -> i.getWeightGrams() * i.getQuantity()).sum();
    }

    void addItem(LoadoutItem item) { loadout.add(item); }

    boolean removeItem(UUID itemId) {
        return loadout.removeIf(i -> itemId.equals(i.getId()));
    }

    boolean hasGear(long gearItemId) {
        return loadout.stream().anyMatch(i -> i.getGearItemId() == gearItemId);
    }

    boolean editable() { return status == Status.DRAFT || status == Status.PACKING_FAILED; }

    boolean deletable() { return editable() || status == Status.CANCELLED; }

    void toggleFavorite() { favorite = !favorite; }

    UUID getId() { return id; }
    UUID getOwnerId() { return ownerId; }
    String getName() { return name; }
    String getDestination() { return destination; }
    Season getSeason() { return season; }
    int getMinTemperatureC() { return minTemperatureC; }
    int getMaxWeightGrams() { return maxWeightGrams; }
    BigDecimal getBudget() { return budget; }
    Status getStatus() { return status; }
    void setStatus(Status status) { this.status = status; }
    boolean isFavorite() { return favorite; }
    long getVersion() { return version; }
    List<LoadoutItem> getLoadout() { return loadout; }
}
