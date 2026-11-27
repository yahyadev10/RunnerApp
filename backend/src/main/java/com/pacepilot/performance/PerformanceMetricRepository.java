package com.pacepilot.performance;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerformanceMetricRepository extends JpaRepository<PerformanceMetric, UUID> {

    Optional<PerformanceMetric> findByUser_IdAndMetricDate(UUID userId, LocalDate metricDate);

    List<PerformanceMetric> findByUser_IdAndMetricDateBetweenOrderByMetricDateAsc(
        UUID userId, LocalDate from, LocalDate to);
}
