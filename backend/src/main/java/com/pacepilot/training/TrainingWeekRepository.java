package com.pacepilot.training;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingWeekRepository extends JpaRepository<TrainingWeek, UUID> {

    List<TrainingWeek> findByTrainingPlan_IdOrderByWeekNumberAsc(UUID trainingPlanId);
}
