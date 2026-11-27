package com.pacepilot.workout;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkoutFeedbackRepository extends JpaRepository<WorkoutFeedback, UUID> {

    Optional<WorkoutFeedback> findByCompletedWorkout_Id(UUID completedWorkoutId);
}
