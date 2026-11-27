package com.pacepilot.adaptation;

import com.pacepilot.adaptation.dto.AdaptationResponse;
import com.pacepilot.adaptation.engine.AdaptationContext;
import com.pacepilot.adaptation.engine.AdaptationEngine;
import com.pacepilot.adaptation.engine.AdaptationResult;
import com.pacepilot.common.error.ResourceNotFoundException;
import com.pacepilot.onboarding.RunnerProfile;
import com.pacepilot.onboarding.RunnerProfileRepository;
import com.pacepilot.training.PlannedWorkout;
import com.pacepilot.training.PlanStatus;
import com.pacepilot.training.PlannedWorkoutRepository;
import com.pacepilot.training.TrainingPlan;
import com.pacepilot.training.TrainingPlanRepository;
import com.pacepilot.training.WorkoutIntensity;
import com.pacepilot.training.WorkoutStatus;
import com.pacepilot.training.WorkoutType;
import com.pacepilot.user.User;
import com.pacepilot.workout.CompletedWorkout;
import com.pacepilot.workout.CompletedWorkoutRepository;
import com.pacepilot.workout.WorkoutFeedback;
import com.pacepilot.workout.WorkoutFeedbackRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdaptationService {

    private static final Logger log = LoggerFactory.getLogger(AdaptationService.class);
    private static final int LOOKBACK_DAYS = 14;
    private static final int FORWARD_DAYS = 14;

    private final TrainingPlanRepository trainingPlanRepository;
    private final PlannedWorkoutRepository plannedWorkoutRepository;
    private final CompletedWorkoutRepository completedWorkoutRepository;
    private final WorkoutFeedbackRepository feedbackRepository;
    private final RunnerProfileRepository runnerProfileRepository;
    private final TrainingAdaptationRepository adaptationRepository;
    private final AdaptationEngine adaptationEngine;

    public AdaptationService(TrainingPlanRepository trainingPlanRepository,
                             PlannedWorkoutRepository plannedWorkoutRepository,
                             CompletedWorkoutRepository completedWorkoutRepository,
                             WorkoutFeedbackRepository feedbackRepository,
                             RunnerProfileRepository runnerProfileRepository,
                             TrainingAdaptationRepository adaptationRepository,
                             AdaptationEngine adaptationEngine) {
        this.trainingPlanRepository = trainingPlanRepository;
        this.plannedWorkoutRepository = plannedWorkoutRepository;
        this.completedWorkoutRepository = completedWorkoutRepository;
        this.feedbackRepository = feedbackRepository;
        this.runnerProfileRepository = runnerProfileRepository;
        this.adaptationRepository = adaptationRepository;
        this.adaptationEngine = adaptationEngine;
    }

    public AdaptationResponse analyze(User user) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        TrainingPlan plan = trainingPlanRepository
            .findFirstByUser_IdAndStatusOrderByCreatedAtDesc(user.getId(), PlanStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("No active training plan"));
        RunnerProfile profile = runnerProfileRepository.findByUser_Id(user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Runner profile not found"));

        Instant recentFrom = today.minusDays(LOOKBACK_DAYS - 1)
            .atStartOfDay(ZoneOffset.UTC).toInstant();
        List<CompletedWorkout> workouts = completedWorkoutRepository
            .findByUser_IdAndStartedAtBetweenOrderByStartedAtAsc(
                user.getId(), recentFrom, Instant.now());
        List<WorkoutFeedback> feedback = workouts.stream()
            .map(workout -> feedbackRepository.findByCompletedWorkout_Id(workout.getId())
                .orElse(null))
            .filter(value -> value != null)
            .toList();

        List<PlannedWorkout> planned = plannedWorkoutRepository
            .findByTrainingWeek_TrainingPlan_User_IdAndTrainingWeek_TrainingPlan_StatusAndScheduledDateBetweenOrderByScheduledDateAsc(
                user.getId(), PlanStatus.ACTIVE, today.minusDays(LOOKBACK_DAYS - 1),
                today.plusDays(FORWARD_DAYS));
        List<PlannedWorkout> pastPlanned = planned.stream()
            .filter(workout -> workout.getScheduledDate().isBefore(today))
            .toList();
        int completedPlanned = (int) pastPlanned.stream()
            .filter(workout -> workout.getStatus() == WorkoutStatus.COMPLETED)
            .count();
        int missed = (int) pastPlanned.stream()
            .filter(workout -> workout.getStatus() == WorkoutStatus.MISSED
                || workout.getStatus() == WorkoutStatus.SKIPPED
                || workout.getStatus() == WorkoutStatus.PLANNED)
            .count();
        BigDecimal consistency = pastPlanned.isEmpty()
            ? null
            : BigDecimal.valueOf(completedPlanned)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(pastPlanned.size()), 1, RoundingMode.HALF_UP);

        BigDecimal recentDistance = workouts.stream()
            .map(CompletedWorkout::getDistanceKm)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal recentWeeklyDistance = recentDistance
            .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        Integer avgPaceDelta = averagePaceDelta(workouts);

        TrainingAdaptation lastProgress = adaptationRepository
            .findFirstByUser_IdAndDecisionAndCreatedAtAfterOrderByCreatedAtDesc(
                user.getId(), AdaptationDecision.PROGRESS,
                Instant.now().minus(30, ChronoUnit.DAYS))
            .orElse(null);
        int daysSinceProgress = lastProgress == null
            ? 999
            : (int) Math.max(0, ChronoUnit.DAYS.between(
                lastProgress.getCreatedAt(), Instant.now()));

        AdaptationContext context = new AdaptationContext(
            workouts.size(),
            average(feedback.stream().map(WorkoutFeedback::getRpe).toList()),
            average(feedback.stream().map(WorkoutFeedback::getTiredness).toList()),
            average(feedback.stream().map(WorkoutFeedback::getRecovery).toList()),
            feedback.stream().anyMatch(value -> Boolean.TRUE.equals(value.getPain())),
            pastPlanned.size(),
            completedPlanned,
            missed,
            consistency,
            avgPaceDelta,
            recentWeeklyDistance,
            profile.getAvgWeeklyDistanceKm(),
            daysSinceProgress
        );

        AdaptationResult result = adaptationEngine.evaluate(context);
        AppliedChanges changes = apply(plan, result.decision(), workouts, today);

        TrainingAdaptation adaptation = new TrainingAdaptation();
        adaptation.setUser(user);
        adaptation.setTrainingPlan(plan);
        adaptation.setPlannedWorkout(changes.primaryWorkout());
        adaptation.setDecision(result.decision());
        adaptation.setReason(result.reason());
        adaptation.setPreviousState(changes.previousState());
        adaptation.setUpdatedState(changes.updatedState());
        adaptation.setParametersChanged(changes.parameters());
        adaptation.setSafetyConsiderations(result.safetyConsiderations());
        adaptationRepository.saveAndFlush(adaptation);

        if (!changes.workouts().isEmpty()) {
            plannedWorkoutRepository.saveAllAndFlush(changes.workouts());
        }
        return toResponse(adaptation);
    }

    public void adaptAfterFeedback(User user) {
        if (trainingPlanRepository
            .findFirstByUser_IdAndStatusOrderByCreatedAtDesc(user.getId(), PlanStatus.ACTIVE)
            .isEmpty()) {
            return;
        }
        try {
            analyze(user);
        } catch (RuntimeException exception) {
            log.warn("Automatic adaptation failed for user {}: {}",
                user.getId(), exception.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<AdaptationResponse> history(User user, int limit) {
        int safeLimit = Math.max(1, Math.min(100, limit));
        return adaptationRepository
            .findByUser_IdOrderByCreatedAtDesc(user.getId(), PageRequest.of(0, safeLimit))
            .stream()
            .map(this::toResponse)
            .toList();
    }

    private AppliedChanges apply(TrainingPlan plan, AdaptationDecision decision,
                                 List<CompletedWorkout> workouts, LocalDate today) {
        if (decision == AdaptationDecision.MAINTAIN || decision == AdaptationDecision.REASSESS) {
            return AppliedChanges.empty();
        }

        List<PlannedWorkout> upcoming = plannedWorkoutRepository
            .findByTrainingWeek_TrainingPlan_IdOrderByScheduledDateAsc(plan.getId())
            .stream()
            .filter(workout -> !workout.getScheduledDate().isBefore(today))
            .filter(workout -> !workout.getScheduledDate().isAfter(today.plusDays(FORWARD_DAYS)))
            .filter(workout -> workout.getStatus() == WorkoutStatus.PLANNED)
            .filter(workout -> workout.getWorkoutType() != WorkoutType.REST_DAY)
            .filter(workout -> workout.getWorkoutType() != WorkoutType.RACE)
            .sorted(Comparator.comparing(PlannedWorkout::getScheduledDate))
            .toList();

        List<PlannedWorkout> candidates = switch (decision) {
            case RECOVER -> upcoming.stream()
                .filter(this::isQualityWorkout)
                .limit(Math.min(3, workouts.size() < 2 ? 2 : 3))
                .toList();
            case REDUCE -> upcoming.stream()
                .filter(workout -> !workout.getScheduledDate().isAfter(today.plusDays(10)))
                .filter(this::isQualityWorkout)
                .limit(4)
                .toList();
            case PROGRESS -> upcoming.stream()
                .filter(this::isProgressTarget)
                .filter(workout -> workout.getPlannedDistanceKm() != null)
                .limit(1)
                .toList();
            default -> List.of();
        };
        if (candidates.isEmpty()) {
            return AppliedChanges.empty();
        }

        List<Map<String, Object>> previous = new ArrayList<>();
        List<Map<String, Object>> updated = new ArrayList<>();
        List<String> parameters = new ArrayList<>();
        List<PlannedWorkout> changed = new ArrayList<>();

        for (PlannedWorkout workout : candidates) {
            previous.add(snapshot(workout));
            List<String> workoutParameters = new ArrayList<>();
            if (decision == AdaptationDecision.RECOVER) {
                workoutParameters.addAll(convertToRecovery(workout));
            } else if (decision == AdaptationDecision.REDUCE) {
                workoutParameters.addAll(reduce(workout));
            } else {
                workoutParameters.addAll(progress(workout));
            }
            if (!workoutParameters.isEmpty()) {
                changed.add(workout);
                updated.add(snapshot(workout));
                parameters.addAll(workoutParameters);
            }
        }

        if (changed.isEmpty()) {
            return AppliedChanges.empty();
        }
        UUID primaryId = changed.get(0).getId();
        return new AppliedChanges(
            changed,
            changed.get(0),
            primaryId,
            Map.of("workouts", previous),
            Map.of("workouts", updated),
            parameters
        );
    }

    private boolean isQualityWorkout(PlannedWorkout workout) {
        if (workout.getIntensity() == WorkoutIntensity.HARD
            || workout.getIntensity() == WorkoutIntensity.MODERATE) {
            return true;
        }
        return workout.getWorkoutType() == WorkoutType.TEMPO_RUN
            || workout.getWorkoutType() == WorkoutType.INTERVAL_TRAINING
            || workout.getWorkoutType() == WorkoutType.THRESHOLD_TRAINING
            || workout.getWorkoutType() == WorkoutType.FARTLEK
            || workout.getWorkoutType() == WorkoutType.LONG_RUN;
    }

    private boolean isProgressTarget(PlannedWorkout workout) {
        return workout.getWorkoutType() == WorkoutType.LONG_RUN
            || workout.getWorkoutType() == WorkoutType.TEMPO_RUN
            || workout.getWorkoutType() == WorkoutType.THRESHOLD_TRAINING
            || workout.getWorkoutType() == WorkoutType.EASY_RUN;
    }

    private List<String> convertToRecovery(PlannedWorkout workout) {
        List<String> changes = new ArrayList<>();
        changes.add(String.format("%s: %s converted to recovery running",
            workout.getScheduledDate(), workout.getWorkoutType()));
        workout.setWorkoutType(WorkoutType.RECOVERY_RUN);
        if (workout.getIntensity() != null) {
            changes.add(String.format("%s: intensity %s -> EASY",
                workout.getScheduledDate(), workout.getIntensity()));
        }
        workout.setIntensity(WorkoutIntensity.EASY);
        scaleWorkout(workout, 0.65, changes);
        adjustPaces(workout, 1.15, changes);
        workout.setPurpose("Recovery run selected by the deterministic adaptation engine.");
        workout.setCoachingExplanation("Recovery takes priority because pain or elevated fatigue "
            + "was reported. Keep the effort conversational and stop if symptoms worsen.");
        return changes;
    }

    private List<String> reduce(PlannedWorkout workout) {
        List<String> changes = new ArrayList<>();
        scaleWorkout(workout, 0.85, changes);
        adjustPaces(workout, 1.08, changes);
        workout.setCoachingExplanation("Volume and pace load were reduced by the deterministic "
            + "adaptation engine after low adherence or elevated fatigue.");
        return changes;
    }

    private List<String> progress(PlannedWorkout workout) {
        List<String> changes = new ArrayList<>();
        if (workout.getPlannedDistanceKm() == null) {
            return changes;
        }
        BigDecimal distance = workout.getPlannedDistanceKm();
        BigDecimal updated = scale(distance, 1.05);
        if (updated.compareTo(distance) <= 0) {
            return changes;
        }
        workout.setPlannedDistanceKm(updated);
        changes.add(String.format("%s: distance %s -> %s km",
            workout.getScheduledDate(), distance.toPlainString(), updated.toPlainString()));
        if (workout.getEstimatedDurationSeconds() != null) {
            int duration = workout.getEstimatedDurationSeconds();
            int updatedDuration = (int) Math.round(duration * 1.05);
            workout.setEstimatedDurationSeconds(updatedDuration);
            changes.add(String.format("%s: duration %s -> %s seconds",
                workout.getScheduledDate(), duration, updatedDuration));
        }
        workout.setCoachingExplanation("A 5% volume increase was applied to one future session "
            + "after several controlled, faster-than-target workouts with strong recovery.");
        return changes;
    }

    private void scaleWorkout(PlannedWorkout workout, double factor, List<String> changes) {
        if (workout.getPlannedDistanceKm() != null) {
            BigDecimal before = workout.getPlannedDistanceKm();
            BigDecimal after = scale(before, factor);
            workout.setPlannedDistanceKm(after);
            changes.add(String.format("%s: distance %s -> %s km",
                workout.getScheduledDate(), before.toPlainString(), after.toPlainString()));
        }
        if (workout.getEstimatedDurationSeconds() != null) {
            int before = workout.getEstimatedDurationSeconds();
            int after = (int) Math.round(before * factor);
            workout.setEstimatedDurationSeconds(after);
            changes.add(String.format("%s: duration %s -> %s seconds",
                workout.getScheduledDate(), before, after));
        }
    }

    private void adjustPaces(PlannedWorkout workout, double factor, List<String> changes) {
        Integer min = workout.getTargetPaceMinSecPerKm();
        Integer max = workout.getTargetPaceMaxSecPerKm();
        if (min == null && max == null) {
            return;
        }
        if (min != null) {
            workout.setTargetPaceMinSecPerKm((int) Math.round(min * factor));
        }
        if (max != null) {
            workout.setTargetPaceMaxSecPerKm((int) Math.round(max * factor));
        }
        changes.add(String.format("%s: target pace eased by %d%%",
            workout.getScheduledDate(), Math.round((factor - 1) * 100)));
    }

    private BigDecimal scale(BigDecimal value, double factor) {
        return value.multiply(BigDecimal.valueOf(factor)).setScale(2, RoundingMode.HALF_UP);
    }

    private Integer averagePaceDelta(List<CompletedWorkout> workouts) {
        List<Integer> deltas = new ArrayList<>();
        for (CompletedWorkout workout : workouts) {
            if (workout.getPlannedWorkout() == null || workout.getAvgPaceSecPerKm() == null) {
                continue;
            }
            Integer target = targetPace(workout.getPlannedWorkout());
            if (target != null) {
                deltas.add(workout.getAvgPaceSecPerKm() - target);
            }
        }
        return average(deltas);
    }

    private Integer targetPace(PlannedWorkout workout) {
        Integer min = workout.getTargetPaceMinSecPerKm();
        Integer max = workout.getTargetPaceMaxSecPerKm();
        if (min != null && max != null) {
            return Math.round((min + max) / 2.0f);
        }
        return min != null ? min : max;
    }

    private Integer average(List<Integer> values) {
        List<Integer> present = values.stream().filter(value -> value != null).toList();
        if (present.isEmpty()) {
            return null;
        }
        return (int) Math.round(present.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    private Map<String, Object> snapshot(PlannedWorkout workout) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", workout.getId());
        snapshot.put("scheduledDate", workout.getScheduledDate());
        snapshot.put("workoutType", workout.getWorkoutType());
        snapshot.put("intensity", workout.getIntensity());
        snapshot.put("plannedDistanceKm", workout.getPlannedDistanceKm());
        snapshot.put("estimatedDurationSeconds", workout.getEstimatedDurationSeconds());
        snapshot.put("targetPaceMinSecPerKm", workout.getTargetPaceMinSecPerKm());
        snapshot.put("targetPaceMaxSecPerKm", workout.getTargetPaceMaxSecPerKm());
        snapshot.put("status", workout.getStatus());
        return snapshot;
    }

    private AdaptationResponse toResponse(TrainingAdaptation adaptation) {
        return new AdaptationResponse(
            adaptation.getId(),
            adaptation.getDecision(),
            adaptation.getReason(),
            adaptation.getTrainingPlan() == null ? null : adaptation.getTrainingPlan().getId(),
            adaptation.getPlannedWorkout() == null ? null : adaptation.getPlannedWorkout().getId(),
            adaptation.getPreviousState(),
            adaptation.getUpdatedState(),
            adaptation.getParametersChanged(),
            adaptation.getSafetyConsiderations(),
            adaptation.getCreatedAt()
        );
    }

    private record AppliedChanges(
        List<PlannedWorkout> workouts,
        PlannedWorkout primaryWorkout,
        UUID primaryWorkoutId,
        Map<String, Object> previousState,
        Map<String, Object> updatedState,
        List<String> parameters
    ) {
        static AppliedChanges empty() {
            return new AppliedChanges(
                List.of(), null, null,
                Map.of("workouts", List.of()),
                Map.of("workouts", List.of()),
                List.of()
            );
        }
    }
}
