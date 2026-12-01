package com.pacepilot.training;

import com.pacepilot.common.error.ConflictException;
import com.pacepilot.common.error.ResourceNotFoundException;
import com.pacepilot.onboarding.RunnerProfile;
import com.pacepilot.onboarding.RunnerProfileRepository;
import com.pacepilot.onboarding.RunningObjective;
import com.pacepilot.onboarding.RunningObjectiveRepository;
import com.pacepilot.onboarding.TrainingAvailability;
import com.pacepilot.onboarding.TrainingAvailabilityRepository;
import com.pacepilot.performance.PerformanceRange;
import com.pacepilot.performance.PerformanceService;
import com.pacepilot.performance.PersonalRecord;
import com.pacepilot.performance.PersonalRecordRepository;
import com.pacepilot.performance.dto.PerformanceSummaryResponse;
import com.pacepilot.training.dto.TrainingPlanResponse;
import com.pacepilot.training.dto.TrainingWeekResponse;
import com.pacepilot.training.dto.WorkoutResponse;
import com.pacepilot.training.engine.AiTrainingPlanGenerator;
import com.pacepilot.training.engine.GeneratedPlan;
import com.pacepilot.training.engine.RunnerPlanInput;
import com.pacepilot.user.User;
import com.pacepilot.workout.CompletedWorkoutService;
import com.pacepilot.workout.dto.CompletedWorkoutResponse;
import com.pacepilot.workout.dto.WorkoutFeedbackResponse;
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
    private final AiTrainingPlanGenerator aiGenerator;
    private final CompletedWorkoutService completedWorkoutService;
    private final PerformanceService performanceService;

    public TrainingPlanService(RunnerProfileRepository runnerProfileRepository,
                               RunningObjectiveRepository runningObjectiveRepository,
                               TrainingAvailabilityRepository trainingAvailabilityRepository,
                               PersonalRecordRepository personalRecordRepository,
                               TrainingPlanRepository trainingPlanRepository,
                               TrainingWeekRepository trainingWeekRepository,
                               PlannedWorkoutRepository plannedWorkoutRepository,
                               AiTrainingPlanGenerator aiGenerator,
                               CompletedWorkoutService completedWorkoutService,
                               PerformanceService performanceService) {
        this.runnerProfileRepository = runnerProfileRepository;
        this.runningObjectiveRepository = runningObjectiveRepository;
        this.trainingAvailabilityRepository = trainingAvailabilityRepository;
        this.personalRecordRepository = personalRecordRepository;
        this.trainingPlanRepository = trainingPlanRepository;
        this.trainingWeekRepository = trainingWeekRepository;
        this.plannedWorkoutRepository = plannedWorkoutRepository;
        this.aiGenerator = aiGenerator;
        this.completedWorkoutService = completedWorkoutService;
        this.performanceService = performanceService;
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

        Map<String, Object> context =
            runnerContext(user, profile, objectives, availability, records);
        GeneratedPlan generated = aiGenerator.generate(
            input, today, profile.getPreferredLanguage(), context);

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

    private Map<String, Object> runnerContext(User user,
                                              RunnerProfile profile,
                                              List<RunningObjective> objectives,
                                              TrainingAvailability availability,
                                              List<PersonalRecord> records) {
        Map<String, Object> context = new LinkedHashMap<>();
        Map<String, Object> profileContext = new LinkedHashMap<>();
        profileContext.put("age", profile.getAge());
        profileContext.put("weightKg", profile.getWeightKg());
        profileContext.put("heightCm", profile.getHeightCm());
        profileContext.put("preferredLanguage", profile.getPreferredLanguage());
        profileContext.put("timeZone", profile.getTimeZone());
        profileContext.put("experienceLevel", profile.getExperienceLevel());
        profileContext.put("experienceMonths", profile.getExperienceMonths());
        profileContext.put("weeklyFrequency", profile.getWeeklyFrequency());
        profileContext.put("avgWeeklyDistanceKm", profile.getAvgWeeklyDistanceKm());
        profileContext.put("comfortableDistanceKm", profile.getComfortableDistanceKm());
        profileContext.put("fatigueLevel", profile.getFatigueLevel());
        profileContext.put("recoveryStatus", profile.getRecoveryStatus());
        profileContext.put("injuries", profile.getInjuries());
        profileContext.put("currentPain", profile.getCurrentPain());
        profileContext.put("sleepHours", profile.getSleepHours());
        context.put("profile", profileContext);

        Map<String, Object> availabilityContext = new LinkedHashMap<>();
        availabilityContext.put("maxSessionMinutes", availability.getMaxSessionMinutes());
        availabilityContext.put("preferredTrainingDays",
            availability.getPreferredTrainingDays());
        context.put("availability", availabilityContext);

        context.put("objectives", objectives.stream().map(objective -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("objectiveType", objective.getObjectiveType());
            item.put("targetRaceDate", objective.getTargetRaceDate());
            item.put("targetTimeSeconds", objective.getTargetTimeSeconds());
            return item;
        }).toList());

        context.put("personalRecords", records.stream().map(record -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("distanceLabel", record.getDistanceLabel());
            item.put("timeSeconds", record.getTimeSeconds());
            return item;
        }).toList());

        context.put("recentWorkouts", completedWorkoutService.history(user, 12).stream()
            .map(this::workoutContext)
            .toList());
        context.put("performanceSummary", performanceContext(
            performanceService.summary(user, PerformanceRange.THIRTY_DAYS)));
        return context;
    }

    private Map<String, Object> workoutContext(CompletedWorkoutResponse workout) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("startedAt", workout.startedAt());
        context.put("finishedAt", workout.finishedAt());
        context.put("distanceKm", workout.distanceKm());
        context.put("durationSeconds", workout.durationSeconds());
        context.put("avgPaceSecPerKm", workout.avgPaceSecPerKm());
        context.put("avgHeartRate", workout.avgHeartRate());
        context.put("elevationGainM", workout.elevationGainM());
        context.put("source", workout.source());
        context.put("feedback", feedbackContext(workout.feedback()));
        return context;
    }

    private Map<String, Object> feedbackContext(WorkoutFeedbackResponse feedback) {
        if (feedback == null) {
            return null;
        }
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("rpe", feedback.rpe());
        context.put("tiredness", feedback.tiredness());
        context.put("recovery", feedback.recovery());
        context.put("pain", feedback.pain());
        context.put("painDetails", feedback.painDetails());
        context.put("comments", feedback.comments());
        return context;
    }

    private Map<String, Object> performanceContext(PerformanceSummaryResponse summary) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("range", summary.range());
        context.put("from", summary.from());
        context.put("to", summary.to());
        context.put("runCount", summary.runCount());
        context.put("totalDistanceKm", summary.totalDistanceKm());
        context.put("totalDurationSeconds", summary.totalDurationSeconds());
        context.put("avgPaceSecPerKm", summary.avgPaceSecPerKm());
        context.put("longestRunKm", summary.longestRunKm());
        context.put("currentWeekDistanceKm", summary.currentWeekDistanceKm());
        context.put("currentMonthDistanceKm", summary.currentMonthDistanceKm());
        context.put("plannedSessions", summary.plannedSessions());
        context.put("completedPlannedSessions", summary.completedPlannedSessions());
        context.put("plannedDistanceKm", summary.plannedDistanceKm());
        context.put("distanceCompletionPct", summary.distanceCompletionPct());
        context.put("consistencyPct", summary.consistencyPct());
        context.put("avgRpe", summary.avgRpe());
        context.put("avgTiredness", summary.avgTiredness());
        context.put("avgRecovery", summary.avgRecovery());
        context.put("painReports", summary.painReports());
        context.put("previousPeriod", summary.previousPeriod());
        context.put("recentComparisons", summary.recentComparisons());
        context.put("personalRecords", summary.personalRecords());
        context.put("insights", summary.insights());
        return context;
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
