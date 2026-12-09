package kz.nomadpack.rental.web;

import java.math.BigDecimal;

public record RentalStatsResponse(
        long totalOrders,
        long confirmedOrders,
        long rejectedOrders,
        long cancelledOrders,
        BigDecimal totalConfirmedRevenue
) {}
