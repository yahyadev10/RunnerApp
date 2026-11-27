package com.pacepilot.training;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlannedWorkoutRepository extends JpaRepository<PlannedWorkout, UUID> {

    List<PlannedWorkout> findByTrainingWeek_TrainingPlan_IdOrderByScheduledDateAsc(UUID trainingPlanId);

    List<PlannedWorkout> findByTrainingWeek_TrainingPlan_User_IdAndTrainingWeek_TrainingPlan_StatusAndScheduledDateBetweenOrderByScheduledDateAsc(
        UUID userId, PlanStatus status, LocalDate from, LocalDate to);

    Optional<PlannedWorkout> findByIdAndUser_Id(UUID id, UUID userId);
}
