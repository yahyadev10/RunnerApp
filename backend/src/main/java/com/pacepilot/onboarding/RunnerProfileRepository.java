package com.pacepilot.onboarding;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunnerProfileRepository extends JpaRepository<RunnerProfile, UUID> {

    Optional<RunnerProfile> findByUser_Id(UUID userId);
}
