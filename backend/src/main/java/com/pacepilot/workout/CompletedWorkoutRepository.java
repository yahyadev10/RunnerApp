package com.pacepilot.workout;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompletedWorkoutRepository extends JpaRepository<CompletedWorkout, UUID> {

    Optional<CompletedWorkout> findByIdAndUser_Id(UUID id, UUID userId);

    Optional<CompletedWorkout> findByUser_IdAndClientWorkoutId(UUID userId, UUID clientWorkoutId);

    List<CompletedWorkout> findByUser_IdOrderByStartedAtDesc(UUID userId, Pageable pageable);

    List<CompletedWorkout> findByUser_IdAndStartedAtBetweenOrderByStartedAtAsc(
        UUID userId, Instant from, Instant to);

    List<CompletedWorkout> findByUser_IdOrderByStartedAtAsc(UUID userId);
}
