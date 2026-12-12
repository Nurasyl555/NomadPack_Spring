package kz.nomadpack.expedition.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.expedition.web.ExpeditionDtos;

@Entity
@Table(name = "expedition_trip")
public class ExpeditionTrip {
    public enum Season { WINTER, SUMMER, EXTREME, ALL_SEASON }

    public enum Status { DRAFT, PENDING_PROVISIONING, READY_FOR_EXPEDITION, PACKING_FAILED, CANCELLED }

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

    public ExpeditionTrip(UUID ownerId, ExpeditionDtos.TripRequest request) {
        this.ownerId = ownerId;
        update(request);
    }

    public void update(ExpeditionDtos.TripRequest r) {
        name = r.name().trim();
        destination = r.destination().trim();
        season = r.season();
        minTemperatureC = r.minTemperatureC();
        maxWeightGrams = r.maxWeightGrams();
        budget = r.budget();
    }

    public boolean survivalReady() {
        boolean sleepingBag = loadout.stream().anyMatch(i ->
                i.getCategory() != null && i.getCategory().equalsIgnoreCase("SLEEPING_BAG")
                        && i.getMinTemperatureC() <= minTemperatureC);
        boolean tent = loadout.stream().anyMatch(i ->
                i.getCategory() != null && i.getCategory().equalsIgnoreCase("TENT")
                        && i.getMinTemperatureC() <= minTemperatureC);
        return sleepingBag && tent;
    }

    public void confirmPending() { status = Status.PENDING_PROVISIONING; }
    public void markReady() { status = Status.READY_FOR_EXPEDITION; }
    public void markPackingFailed() { status = Status.PACKING_FAILED; }
    public void markCancelled() { status = Status.CANCELLED; }

    public int totalWeightGrams() {
        return loadout.stream().mapToInt(i -> i.getWeightGrams() * i.getQuantity()).sum();
    }

    public Weight totalWeight() { return new Weight(totalWeightGrams()); }

    public Weight weightLimit() { return new Weight(maxWeightGrams); }

    public void addItem(LoadoutItem item) { loadout.add(item); }

    public boolean removeItem(UUID itemId) {
        return loadout.removeIf(i -> itemId.equals(i.getId()));
    }

    public boolean hasGear(long gearItemId) {
        return loadout.stream().anyMatch(i -> i.getGearItemId() == gearItemId);
    }

    public boolean editable() { return status == Status.DRAFT || status == Status.PACKING_FAILED; }

    public boolean deletable() { return editable() || status == Status.CANCELLED; }

    public void toggleFavorite() { favorite = !favorite; }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public String getName() { return name; }
    public String getDestination() { return destination; }
    public Season getSeason() { return season; }
    public int getMinTemperatureC() { return minTemperatureC; }
    public int getMaxWeightGrams() { return maxWeightGrams; }
    public BigDecimal getBudget() { return budget; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public boolean isFavorite() { return favorite; }
    public long getVersion() { return version; }
    public List<LoadoutItem> getLoadout() { return loadout; }
}