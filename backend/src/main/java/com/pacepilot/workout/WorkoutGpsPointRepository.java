package com.pacepilot.workout;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkoutGpsPointRepository extends JpaRepository<WorkoutGpsPoint, Long> {

    List<WorkoutGpsPoint> findByCompletedWorkout_IdOrderBySequenceNumberAsc(UUID completedWorkoutId);

    long countByCompletedWorkout_Id(UUID completedWorkoutId);

    void deleteByCompletedWorkout_Id(UUID completedWorkoutId);
}
