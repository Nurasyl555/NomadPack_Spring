package kz.nomadpack.expedition.domain;

/** Value Object: вес в граммах. */
public record Weight(int grams) {
    public Weight {
        if (grams < 0) throw new IllegalArgumentException("Weight cannot be negative");
    }

    public Weight plus(Weight other) { return new Weight(grams + other.grams); }

    public boolean exceeds(Weight limit) { return grams > limit.grams; }
}