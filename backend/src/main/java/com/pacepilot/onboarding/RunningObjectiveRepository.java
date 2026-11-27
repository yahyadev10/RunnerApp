package com.pacepilot.onboarding;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunningObjectiveRepository extends JpaRepository<RunningObjective, UUID> {

    List<RunningObjective> findByRunnerProfile_IdOrderByCreatedAtAsc(UUID runnerProfileId);

    void deleteByRunnerProfile_Id(UUID runnerProfileId);
}
