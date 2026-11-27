package com.pacepilot.adaptation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingAdaptationRepository extends JpaRepository<TrainingAdaptation, UUID> {

    List<TrainingAdaptation> findByUser_IdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Optional<TrainingAdaptation> findFirstByUser_IdAndTrainingPlan_IdOrderByCreatedAtDesc(
        UUID userId, UUID trainingPlanId);

    Optional<TrainingAdaptation> findFirstByUser_IdAndDecisionAndCreatedAtAfterOrderByCreatedAtDesc(
        UUID userId, AdaptationDecision decision, Instant after);
}
