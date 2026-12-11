package kz.nomadpack.gear.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "wardrobe_item")
public class WardrobeItemEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gear_item_id", nullable = false, updatable = false)
    private GearEntity gear;

    protected WardrobeItemEntity() {}

    public WardrobeItemEntity(UUID ownerId, GearEntity gear) {
        this.ownerId = ownerId;
        this.gear = gear;
    }

    public Long getId() { return id; }
    public GearEntity getGear() { return gear; }
}
