package com.pacepilot.training;

import com.pacepilot.common.error.ConflictException;
import com.pacepilot.common.error.ResourceNotFoundException;
import com.pacepilot.onboarding.RunnerProfile;
import com.pacepilot.onboarding.RunnerProfileRepository;
import com.pacepilot.onboarding.RunningObjective;
import com.pacepilot.onboarding.RunningObjectiveRepository;
import com.pacepilot.onboarding.TrainingAvailability;
import com.pacepilot.onboarding.TrainingAvailabilityRepository;
import com.pacepilot.performance.PersonalRecord;
import com.pacepilot.performance.PersonalRecordRepository;
import com.pacepilot.training.dto.TrainingPlanResponse;
import com.pacepilot.training.dto.TrainingWeekResponse;
import com.pacepilot.training.dto.WorkoutResponse;
import com.pacepilot.training.engine.GeneratedPlan;
import com.pacepilot.training.engine.RunnerPlanInput;
import com.pacepilot.training.engine.TrainingPlanGenerator;
import com.pacepilot.user.User;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TrainingPlanService {

    private final RunnerProfileRepository runnerProfileRepository;
    private final RunningObjectiveRepository runningObjectiveRepository;
    private final TrainingAvailabilityRepository trainingAvailabilityRepository;
    private final PersonalRecordRepository personalRecordRepository;
    private final TrainingPlanRepository trainingPlanRepository;
    private final TrainingWeekRepository trainingWeekRepository;
    private final PlannedWorkoutRepository plannedWorkoutRepository;
    private final TrainingPlanGenerator generator;

    public TrainingPlanService(RunnerProfileRepository runnerProfileRepository,
                               RunningObjectiveRepository runningObjectiveRepository,
                               TrainingAvailabilityRepository trainingAvailabilityRepository,
                               PersonalRecordRepository personalRecordRepository,
                               TrainingPlanRepository trainingPlanRepository,
                               TrainingWeekRepository trainingWeekRepository,
                               PlannedWorkoutRepository plannedWorkoutRepository,
                               TrainingPlanGenerator generator) {
        this.runnerProfileRepository = runnerProfileRepository;
        this.runningObjectiveRepository = runningObjectiveRepository;
        this.trainingAvailabilityRepository = trainingAvailabilityRepository;
        this.personalRecordRepository = personalRecordRepository;
        this.trainingPlanRepository = trainingPlanRepository;
        this.trainingWeekRepository = trainingWeekRepository;
        this.plannedWorkoutRepository = plannedWorkoutRepository;
        this.generator = generator;
    }

    public TrainingPlanResponse generate(User user) {
        RunnerProfile profile = runnerProfileRepository.findByUser_Id(user.getId())
            .orElseThrow(() -> new ConflictException(
                "Complete onboarding before generating a training plan"));
        if (profile.getOnboardingCompletedAt() == null) {
            throw new ConflictException("Complete onboarding before generating a training plan");
        }
        List<RunningObjective> objectives =
            runningObjectiveRepository.findByRunnerProfile_IdOrderByCreatedAtAsc(profile.getId());
        TrainingAvailability availability = trainingAvailabilityRepository
            .findByRunnerProfile_Id(profile.getId())
            .orElseThrow(() -> new IllegalArgumentException(
                "Training availability is required to generate a plan"));
        List<PersonalRecord> records =
            personalRecordRepository.findByUser_IdOrderByDistanceLabelAsc(user.getId());

        LocalDate today = LocalDate.now(zone(profile.getTimeZone()));
        RunnerPlanInput input = new RunnerPlanInput(
            profile.getExperienceLevel(),
            profile.getExperienceMonths(),
            profile.getWeeklyFrequency(),
            profile.getAvgWeeklyDistanceKm(),
            profile.getComfortableDistanceKm(),
            availability.getMaxSessionMinutes(),
            profile.getFatigueLevel(),
            profile.getRecoveryStatus(),
            profile.getCurrentPain() != null && !profile.getCurrentPain().isBlank(),
            availability.getPreferredTrainingDays().stream()
                .map(java.time.DayOfWeek::valueOf)
                .toList(),
            objectives.stream().map(RunningObjective::getObjectiveType).toList(),
            objectives.stream()
                .map(RunningObjective::getTargetRaceDate)
                .filter(value -> value != null)
                .findFirst()
                .orElse(null),
            objectives.stream()
                .map(RunningObjective::getTargetTimeSeconds)
                .filter(value -> value != null)
                .findFirst()
                .orElse(null),
            records.stream()
                .map(record -> new RunnerPlanInput.PersonalRecordInput(
                    record.getDistanceLabel(), record.getTimeSeconds()))
                .toList()
        );

        GeneratedPlan generated = generator.generate(input, today);

        List<TrainingPlan> activePlans =
            trainingPlanRepository.findByUser_IdAndStatus(user.getId(), PlanStatus.ACTIVE);
        activePlans.forEach(plan -> plan.setStatus(PlanStatus.ARCHIVED));
        if (!activePlans.isEmpty()) {
            trainingPlanRepository.saveAllAndFlush(activePlans);
        }

        TrainingPlan plan = new TrainingPlan();
        plan.setUser(user);
        plan.setObjectiveType(generated.objectiveType());
        plan.setStartDate(generated.startDate());
        plan.setEndDate(generated.endDate());
        plan.setTotalWeeks(generated.totalWeeks());
        plan.setWeeklyMileageTargetKm(generated.weeklyMileageTargetKm());
        plan.setStatus(PlanStatus.ACTIVE);
        trainingPlanRepository.saveAndFlush(plan);

        List<TrainingWeek> weekEntities = new ArrayList<>();
        Map<Integer, TrainingWeek> weeksByNumber = new LinkedHashMap<>();
        for (GeneratedPlan.GeneratedWeek generatedWeek : generated.weeks()) {
            TrainingWeek week = new TrainingWeek();
            week.setTrainingPlan(plan);
            week.setWeekNumber(generatedWeek.weekNumber());
            week.setStartDate(generatedWeek.startDate());
            week.setEndDate(generatedWeek.endDate());
            week.setPhase(generatedWeek.phase());
            week.setTargetDistanceKm(generatedWeek.targetDistanceKm());
            week.setTargetSessions(generatedWeek.targetSessions());
            weekEntities.add(week);
            weeksByNumber.put(generatedWeek.weekNumber(), week);
        }
        trainingWeekRepository.saveAllAndFlush(weekEntities);

        List<PlannedWorkout> workoutEntities = new ArrayList<>();
        for (GeneratedPlan.GeneratedWeek generatedWeek : generated.weeks()) {
            TrainingWeek week = weeksByNumber.get(generatedWeek.weekNumber());
            for (GeneratedPlan.GeneratedWorkout generatedWorkout : generatedWeek.workouts()) {
                PlannedWorkout workout = new PlannedWorkout();
                workout.setTrainingWeek(week);
                workout.setUser(user);
                workout.setScheduledDate(generatedWorkout.scheduledDate());
                workout.setWorkoutType(generatedWorkout.workoutType());
                workout.setPlannedDistanceKm(generatedWorkout.plannedDistanceKm());
                workout.setEstimatedDurationSeconds(generatedWorkout.estimatedDurationSeconds());
                workout.setTargetPaceMinSecPerKm(generatedWorkout.targetPaceMinSecPerKm());
                workout.setTargetPaceMaxSecPerKm(generatedWorkout.targetPaceMaxSecPerKm());
                workout.setIntensity(generatedWorkout.intensity());
                workout.setWarmupInstructions(generatedWorkout.warmupInstructions());
                workout.setMainInstructions(generatedWorkout.mainInstructions());
                workout.setRecoveryIntervals(generatedWorkout.recoveryIntervals());
                workout.setCooldownInstructions(generatedWorkout.cooldownInstructions());
                workout.setPurpose(generatedWorkout.purpose());
                workout.setCoachingExplanation(generatedWorkout.coachingExplanation());
                workout.setStatus(WorkoutStatus.PLANNED);
                workoutEntities.add(workout);
            }
        }
        plannedWorkoutRepository.saveAllAndFlush(workoutEntities);

        return toResponse(plan);
    }

    @Transactional(readOnly = true)
    public TrainingPlanResponse current(User user) {
        TrainingPlan plan = trainingPlanRepository
            .findFirstByUser_IdAndStatusOrderByCreatedAtDesc(user.getId(), PlanStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("No active training plan"));
        return toResponse(plan);
    }

    @Transactional(readOnly = true)
    public TrainingPlanResponse get(User user, UUID planId) {
        TrainingPlan plan = ownedPlan(user, planId);
        return toResponse(plan);
    }

    @Transactional(readOnly = true)
    public List<TrainingWeekResponse> weeks(User user, UUID planId) {
        TrainingPlan plan = ownedPlan(user, planId);
        List<TrainingWeek> weeks =
            trainingWeekRepository.findByTrainingPlan_IdOrderByWeekNumberAsc(plan.getId());
        Map<UUID, List<WorkoutResponse>> workoutsByWeek = workoutsByWeek(plan.getId());
        return weeks.stream()
            .map(week -> toWeekResponse(week, workoutsByWeek.getOrDefault(week.getId(), List.of())))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<WorkoutResponse> upcoming(User user, int days) {
        int safeDays = Math.max(1, Math.min(90, days));
        LocalDate from = today(user);
        LocalDate to = from.plusDays(safeDays);
        return plannedWorkoutRepository
            .findByTrainingWeek_TrainingPlan_User_IdAndTrainingWeek_TrainingPlan_StatusAndScheduledDateBetweenOrderByScheduledDateAsc(
                user.getId(), PlanStatus.ACTIVE, from, to)
            .stream()
            .map(this::toWorkoutResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public WorkoutResponse workout(User user, UUID workoutId) {
        PlannedWorkout workout = plannedWorkoutRepository.findByIdAndUser_Id(workoutId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Workout not found"));
        return toWorkoutResponse(workout);
    }

    private TrainingPlan ownedPlan(User user, UUID planId) {
        return trainingPlanRepository.findByIdAndUser_Id(planId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Training plan not found"));
    }

    private TrainingPlanResponse toResponse(TrainingPlan plan) {
        List<TrainingWeek> weeks =
            trainingWeekRepository.findByTrainingPlan_IdOrderByWeekNumberAsc(plan.getId());
        Map<UUID, List<WorkoutResponse>> workoutsByWeek = workoutsByWeek(plan.getId());
        List<TrainingWeekResponse> weekResponses = weeks.stream()
            .map(week -> toWeekResponse(week, workoutsByWeek.getOrDefault(week.getId(), List.of())))
            .toList();
        return new TrainingPlanResponse(
            plan.getId(),
            plan.getObjectiveType(),
            plan.getStartDate(),
            plan.getEndDate(),
            plan.getTotalWeeks(),
            plan.getWeeklyMileageTargetKm(),
            plan.getStatus(),
            plan.getCreatedAt(),
            weekResponses
        );
    }

    private Map<UUID, List<WorkoutResponse>> workoutsByWeek(UUID planId) {
        List<PlannedWorkout> workouts =
            plannedWorkoutRepository.findByTrainingWeek_TrainingPlan_IdOrderByScheduledDateAsc(planId);
        Map<UUID, List<WorkoutResponse>> grouped = new LinkedHashMap<>();
        for (PlannedWorkout workout : workouts) {
            grouped.computeIfAbsent(workout.getTrainingWeek().getId(), key -> new ArrayList<>())
                .add(toWorkoutResponse(workout));
        }
        return grouped;
    }

    private TrainingWeekResponse toWeekResponse(TrainingWeek week, List<WorkoutResponse> workouts) {
        return new TrainingWeekResponse(
            week.getId(),
            week.getWeekNumber(),
            week.getStartDate(),
            week.getEndDate(),
            week.getPhase(),
            week.getTargetDistanceKm(),
            week.getTargetSessions(),
            workouts
        );
    }

    private WorkoutResponse toWorkoutResponse(PlannedWorkout workout) {
        TrainingWeek week = workout.getTrainingWeek();
        return new WorkoutResponse(
            workout.getId(),
            week.getTrainingPlan().getId(),
            week.getWeekNumber(),
            week.getPhase(),
            workout.getScheduledDate(),
            workout.getScheduledDate().getDayOfWeek(),
            workout.getWorkoutType(),
            workout.getPlannedDistanceKm(),
            workout.getEstimatedDurationSeconds(),
            workout.getTargetPaceMinSecPerKm(),
            workout.getTargetPaceMaxSecPerKm(),
            workout.getIntensity(),
            workout.getWarmupInstructions(),
            workout.getMainInstructions(),
            workout.getRecoveryIntervals(),
            workout.getCooldownInstructions(),
            workout.getPurpose(),
            workout.getCoachingExplanation(),
            workout.getStatus()
        );
    }

    private LocalDate today(User user) {
        return runnerProfileRepository.findByUser_Id(user.getId())
            .map(profile -> LocalDate.now(zone(profile.getTimeZone())))
            .orElse(LocalDate.now());
    }

    private ZoneId zone(String timeZone) {
        try {
            return ZoneId.of(timeZone);
        } catch (DateTimeException exception) {
            return ZoneId.of("UTC");
        }
    }
}
