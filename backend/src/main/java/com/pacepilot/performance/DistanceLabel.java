package com.pacepilot.performance;

import java.math.BigDecimal;
import java.util.List;

public enum DistanceLabel {
    ONE_K(new BigDecimal("1.0")),
    FIVE_K(new BigDecimal("5.0")),
    TEN_K(new BigDecimal("10.0")),
    HALF_MARATHON(new BigDecimal("21.0975")),
    MARATHON(new BigDecimal("42.195")),
    OTHER(null);

    private final BigDecimal targetDistanceKm;

    DistanceLabel(BigDecimal targetDistanceKm) {
        this.targetDistanceKm = targetDistanceKm;
    }

    public BigDecimal targetDistanceKm() {
        return targetDistanceKm;
    }

    public static List<DistanceLabel> recordLabels() {
        return List.of(ONE_K, FIVE_K, TEN_K, HALF_MARATHON, MARATHON);
    }
}
