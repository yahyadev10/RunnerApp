package com.pacepilot.onboarding;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingAvailabilityRepository extends JpaRepository<TrainingAvailability, UUID> {

    Optional<TrainingAvailability> findByRunnerProfile_Id(UUID runnerProfileId);
}
