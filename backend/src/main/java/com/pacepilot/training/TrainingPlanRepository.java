package com.pacepilot.training;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingPlanRepository extends JpaRepository<TrainingPlan, UUID> {

    Optional<TrainingPlan> findFirstByUser_IdAndStatusOrderByCreatedAtDesc(UUID userId, PlanStatus status);

    List<TrainingPlan> findByUser_IdAndStatus(UUID userId, PlanStatus status);

    Optional<TrainingPlan> findByIdAndUser_Id(UUID id, UUID userId);
}
