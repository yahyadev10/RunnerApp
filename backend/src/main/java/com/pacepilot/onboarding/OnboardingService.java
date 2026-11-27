package com.pacepilot.onboarding;

import com.pacepilot.onboarding.dto.OnboardingData;
import com.pacepilot.onboarding.dto.OnboardingRequest;
import com.pacepilot.onboarding.dto.OnboardingStatusResponse;
import com.pacepilot.performance.DistanceLabel;
import com.pacepilot.performance.PersonalRecord;
import com.pacepilot.performance.PersonalRecordRepository;
import com.pacepilot.user.User;
import com.pacepilot.user.UserRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OnboardingService {

    private static final Set<ObjectiveType> RACE_OBJECTIVES = EnumSet.of(
        ObjectiveType.RACE_5K,
        ObjectiveType.RACE_10K,
        ObjectiveType.RACE_HALF_MARATHON,
        ObjectiveType.RACE_MARATHON
    );

    private final RunnerProfileRepository runnerProfileRepository;
    private final RunningObjectiveRepository runningObjectiveRepository;
    private final TrainingAvailabilityRepository trainingAvailabilityRepository;
    private final PersonalRecordRepository personalRecordRepository;
    private final UserRepository userRepository;

    public OnboardingService(RunnerProfileRepository runnerProfileRepository,
                             RunningObjectiveRepository runningObjectiveRepository,
                             TrainingAvailabilityRepository trainingAvailabilityRepository,
                             PersonalRecordRepository personalRecordRepository,
                             UserRepository userRepository) {
        this.runnerProfileRepository = runnerProfileRepository;
        this.runningObjectiveRepository = runningObjectiveRepository;
        this.trainingAvailabilityRepository = trainingAvailabilityRepository;
        this.personalRecordRepository = personalRecordRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public OnboardingStatusResponse status(User user) {
        return runnerProfileRepository.findByUser_Id(user.getId())
            .map(profile -> toStatus(user, profile))
            .orElseGet(() -> new OnboardingStatusResponse(false, null, null));
    }

    public OnboardingStatusResponse saveDraft(User user, OnboardingRequest request) {
        RunnerProfile profile = getOrCreateProfile(user);
        apply(user, profile, request);
        return status(user);
    }

    public OnboardingStatusResponse complete(User user, OnboardingRequest request) {
        validateForCompletion(request);
        RunnerProfile profile = getOrCreateProfile(user);
        apply(user, profile, request);
        if (profile.getOnboardingCompletedAt() == null) {
            profile.setOnboardingCompletedAt(java.time.Instant.now());
        }
        runnerProfileRepository.saveAndFlush(profile);
        return status(user);
    }

    private RunnerProfile getOrCreateProfile(User user) {
        return runnerProfileRepository.findByUser_Id(user.getId())
            .orElseGet(() -> {
                RunnerProfile profile = new RunnerProfile();
                profile.setUser(user);
                return runnerProfileRepository.saveAndFlush(profile);
            });
    }

    private void apply(User user, RunnerProfile profile, OnboardingRequest request) {
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
            userRepository.save(user);
        }

        profile.setAge(request.age());
        profile.setWeightKg(request.weightKg());
        profile.setHeightCm(request.heightCm());
        if (request.preferredLanguage() != null) {
            profile.setPreferredLanguage(request.preferredLanguage());
        }
        if (request.timeZone() != null) {
            profile.setTimeZone(request.timeZone());
        }
        profile.setExperienceLevel(request.experienceLevel());
        profile.setExperienceMonths(request.experienceMonths());
        profile.setWeeklyFrequency(request.weeklyFrequency());
        profile.setAvgWeeklyDistanceKm(request.avgWeeklyDistanceKm());
        profile.setComfortableDistanceKm(request.comfortableDistanceKm());
        profile.setFatigueLevel(request.fatigueLevel());
        profile.setRecoveryStatus(request.recoveryStatus());
        profile.setInjuries(trimToNull(request.injuries()));
        profile.setCurrentPain(trimToNull(request.currentPain()));
        profile.setSleepHours(request.sleepHours());
        runnerProfileRepository.saveAndFlush(profile);

        replaceObjectives(profile, request);
        replaceAvailability(profile, request);
        replacePersonalRecords(user, request);
    }

    private void replaceObjectives(RunnerProfile profile, OnboardingRequest request) {
        if (request.objectives() == null) {
            return;
        }
        runningObjectiveRepository.deleteByRunnerProfile_Id(profile.getId());
        runningObjectiveRepository.flush();

        Set<ObjectiveType> unique = new LinkedHashSet<>(request.objectives());
        List<RunningObjective> rows = new ArrayList<>();
        for (ObjectiveType type : unique) {
            RunningObjective objective = new RunningObjective();
            objective.setRunnerProfile(profile);
            objective.setObjectiveType(type);
            if (RACE_OBJECTIVES.contains(type)) {
                objective.setTargetRaceDate(request.targetRaceDate());
                objective.setTargetTimeSeconds(request.targetTimeSeconds());
            }
            rows.add(objective);
        }
        runningObjectiveRepository.saveAllAndFlush(rows);
    }

    private void replaceAvailability(RunnerProfile profile, OnboardingRequest request) {
        if (request.trainingDaysPerWeek() == null) {
            return;
        }
        TrainingAvailability availability = trainingAvailabilityRepository
            .findByRunnerProfile_Id(profile.getId())
            .orElseGet(() -> {
                TrainingAvailability created = new TrainingAvailability();
                created.setRunnerProfile(profile);
                return created;
            });

        availability.setTrainingDaysPerWeek(request.trainingDaysPerWeek());
        availability.setPreferredTrainingDays(toStoredDays(request.preferredTrainingDays()));
        availability.setRestDays(toStoredDays(request.restDays()));
        availability.setMaxSessionMinutes(request.maxSessionMinutes());
        trainingAvailabilityRepository.saveAndFlush(availability);
    }

    private void replacePersonalRecords(User user, OnboardingRequest request) {
        if (request.personalRecords() == null) {
            return;
        }
        personalRecordRepository.deleteByUser_IdAndCompletedWorkoutIdIsNull(user.getId());
        personalRecordRepository.flush();

        List<PersonalRecord> rows = new ArrayList<>();
        Set<DistanceLabel> seen = new HashSet<>();
        for (OnboardingRequest.PersonalRecordDto record : request.personalRecords()) {
            if (record == null || record.distanceLabel() == null || record.timeSeconds() == null) {
                continue;
            }
            if (!seen.add(record.distanceLabel())) {
                continue;
            }
            PersonalRecord entity = new PersonalRecord();
            entity.setUser(user);
            entity.setDistanceLabel(record.distanceLabel());
            entity.setTimeSeconds(record.timeSeconds());
            entity.setAchievedOn(record.achievedOn());
            rows.add(entity);
        }
        personalRecordRepository.saveAllAndFlush(rows);
    }

    private void validateForCompletion(OnboardingRequest request) {
        if (request.timeZone() == null || request.timeZone().isBlank()) {
            throw new IllegalArgumentException("Time zone is required");
        }
        try {
            ZoneId.of(request.timeZone());
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Invalid time zone: " + request.timeZone());
        }

        if (request.objectives() == null || request.objectives().isEmpty()) {
            throw new IllegalArgumentException("Select at least one training objective");
        }
        if (new HashSet<>(request.objectives()).size() != request.objectives().size()) {
            throw new IllegalArgumentException("Objectives must be unique");
        }

        boolean hasRaceObjective = request.objectives().stream().anyMatch(RACE_OBJECTIVES::contains);
        if (hasRaceObjective) {
            if (request.targetRaceDate() == null) {
                throw new IllegalArgumentException("A target race date is required for race objectives");
            }
            if (!request.targetRaceDate().isAfter(LocalDate.now())) {
                throw new IllegalArgumentException("The target race date must be in the future");
            }
        }

        if (request.preferredTrainingDays() == null || request.preferredTrainingDays().isEmpty()) {
            throw new IllegalArgumentException("Select the days you can train");
        }
        List<DayOfWeek> preferred = request.preferredTrainingDays();
        if (new HashSet<>(preferred).size() != preferred.size()) {
            throw new IllegalArgumentException("Preferred training days must be unique");
        }
        if (request.trainingDaysPerWeek() != null
            && preferred.size() != request.trainingDaysPerWeek()) {
            throw new IllegalArgumentException(
                "Preferred training days must match the number of training days per week");
        }

        List<DayOfWeek> rest = request.restDays() == null ? List.of() : request.restDays();
        if (new HashSet<>(rest).size() != rest.size()) {
            throw new IllegalArgumentException("Rest days must be unique");
        }
        Set<DayOfWeek> overlap = new HashSet<>(preferred);
        overlap.retainAll(rest);
        if (!overlap.isEmpty()) {
            throw new IllegalArgumentException("A day cannot be both a training day and a rest day");
        }

        if (request.personalRecords() != null) {
            Set<DistanceLabel> labels = new HashSet<>();
            for (OnboardingRequest.PersonalRecordDto record : request.personalRecords()) {
                if (record == null || record.distanceLabel() == null) {
                    throw new IllegalArgumentException("Personal records must include a distance");
                }
                if (!labels.add(record.distanceLabel())) {
                    throw new IllegalArgumentException("Personal record distances must be unique");
                }
                if (record.timeSeconds() == null || record.timeSeconds() <= 0) {
                    throw new IllegalArgumentException("Personal record times must be positive");
                }
            }
        }
    }

    private OnboardingStatusResponse toStatus(User user, RunnerProfile profile) {
        List<RunningObjective> objectives =
            runningObjectiveRepository.findByRunnerProfile_IdOrderByCreatedAtAsc(profile.getId());
        TrainingAvailability availability = trainingAvailabilityRepository
            .findByRunnerProfile_Id(profile.getId())
            .orElse(null);
        List<PersonalRecord> records =
            personalRecordRepository.findByUser_IdOrderByDistanceLabelAsc(user.getId());

        LocalDate targetRaceDate = objectives.stream()
            .map(RunningObjective::getTargetRaceDate)
            .filter(value -> value != null)
            .findFirst()
            .orElse(null);
        Integer targetTimeSeconds = objectives.stream()
            .map(RunningObjective::getTargetTimeSeconds)
            .filter(value -> value != null)
            .findFirst()
            .orElse(null);

        OnboardingData data = new OnboardingData(
            user.getFullName(),
            profile.getAge(),
            profile.getWeightKg(),
            profile.getHeightCm(),
            profile.getPreferredLanguage(),
            profile.getTimeZone(),
            profile.getExperienceLevel(),
            profile.getExperienceMonths(),
            profile.getWeeklyFrequency(),
            profile.getAvgWeeklyDistanceKm(),
            profile.getComfortableDistanceKm(),
            objectives.stream().map(RunningObjective::getObjectiveType).toList(),
            targetRaceDate,
            targetTimeSeconds,
            availability == null ? null : availability.getTrainingDaysPerWeek(),
            availability == null ? List.of() : toDays(availability.getPreferredTrainingDays()),
            availability == null ? List.of() : toDays(availability.getRestDays()),
            availability == null ? null : availability.getMaxSessionMinutes(),
            profile.getFatigueLevel(),
            profile.getRecoveryStatus(),
            profile.getInjuries(),
            profile.getCurrentPain(),
            profile.getSleepHours(),
            records.stream()
                .map(record -> new OnboardingRequest.PersonalRecordDto(
                    record.getDistanceLabel(), record.getTimeSeconds(), record.getAchievedOn()))
                .toList()
        );

        return new OnboardingStatusResponse(
            profile.getOnboardingCompletedAt() != null,
            profile.getOnboardingCompletedAt(),
            data
        );
    }

    private List<String> toStoredDays(List<DayOfWeek> days) {
        if (days == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(days.stream().map(DayOfWeek::name).distinct().toList());
    }

    private List<DayOfWeek> toDays(List<String> days) {
        if (days == null) {
            return List.of();
        }
        return days.stream().map(DayOfWeek::valueOf).toList();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
