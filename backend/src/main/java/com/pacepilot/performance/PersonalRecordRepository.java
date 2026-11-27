package com.pacepilot.performance;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PersonalRecordRepository extends JpaRepository<PersonalRecord, UUID> {

    List<PersonalRecord> findByUser_IdOrderByDistanceLabelAsc(UUID userId);

    Optional<PersonalRecord> findByUser_IdAndDistanceLabel(UUID userId, DistanceLabel distanceLabel);

    void deleteByUser_IdAndCompletedWorkoutIdIsNull(UUID userId);
}
