package com.pacepilot.performance;

import com.pacepilot.performance.dto.PersonalRecordResponse;
import com.pacepilot.user.User;
import com.pacepilot.user.UserRepository;
import com.pacepilot.workout.CompletedWorkout;
import com.pacepilot.workout.CompletedWorkoutRepository;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PersonalRecordService {

    private static final BigDecimal MINIMUM_TOLERANCE_KM = new BigDecimal("0.05");
    private static final BigDecimal TOLERANCE_RATIO = new BigDecimal("0.02");

    private final CompletedWorkoutRepository completedWorkoutRepository;
    private final PersonalRecordRepository personalRecordRepository;
    private final UserRepository userRepository;

    public PersonalRecordService(CompletedWorkoutRepository completedWorkoutRepository,
                                 PersonalRecordRepository personalRecordRepository,
                                 UserRepository userRepository) {
        this.completedWorkoutRepository = completedWorkoutRepository;
        this.personalRecordRepository = personalRecordRepository;
        this.userRepository = userRepository;
    }

    public void updateForWorkout(User user, CompletedWorkout workout) {
        for (DistanceLabel label : DistanceLabel.recordLabels()) {
            if (qualifies(workout.getDistanceKm(), label)) {
                upsertBest(user, label, workout);
            }
        }
    }

    public List<PersonalRecordResponse> refresh(User user) {
        List<CompletedWorkout> workouts =
            completedWorkoutRepository.findByUser_IdOrderByStartedAtAsc(user.getId());
        Map<DistanceLabel, CompletedWorkout> best = new EnumMap<>(DistanceLabel.class);
        for (CompletedWorkout workout : workouts) {
            for (DistanceLabel label : DistanceLabel.recordLabels()) {
                if (qualifies(workout.getDistanceKm(), label)) {
                    CompletedWorkout current = best.get(label);
                    if (current == null
                        || workout.getDurationSeconds() < current.getDurationSeconds()) {
                        best.put(label, workout);
                    }
                }
            }
        }

        List<PersonalRecord> existing =
            personalRecordRepository.findByUser_IdOrderByDistanceLabelAsc(user.getId());
        for (PersonalRecord record : existing) {
            if (!best.containsKey(record.getDistanceLabel())) {
                personalRecordRepository.delete(record);
            }
        }

        Map<DistanceLabel, PersonalRecord> persisted = new LinkedHashMap<>();
        for (DistanceLabel label : DistanceLabel.recordLabels()) {
            CompletedWorkout workout = best.get(label);
            if (workout != null) {
                persisted.put(label, upsertBest(user, label, workout));
            }
        }

        List<PersonalRecordResponse> responses = new ArrayList<>();
        for (DistanceLabel label : DistanceLabel.recordLabels()) {
            PersonalRecord record = persisted.get(label);
            CompletedWorkout workout = best.get(label);
            if (record != null && workout != null) {
                responses.add(toResponse(record, workout));
            }
        }
        return responses;
    }

    private PersonalRecord upsertBest(User user, DistanceLabel label, CompletedWorkout workout) {
        userRepository.findByIdForUpdate(user.getId()).orElseThrow();
        PersonalRecord record = personalRecordRepository
            .findByUser_IdAndDistanceLabel(user.getId(), label)
            .orElseGet(() -> {
                PersonalRecord created = new PersonalRecord();
                created.setUser(user);
                created.setDistanceLabel(label);
                return created;
            });

        boolean better = record.getTimeSeconds() == null
            || workout.getDurationSeconds() < record.getTimeSeconds();
        if (!better) {
            return record;
        }

        record.setTimeSeconds(workout.getDurationSeconds());
        record.setAchievedOn(workout.getStartedAt().atZone(ZoneOffset.UTC).toLocalDate());
        record.setCompletedWorkoutId(workout.getId());
        return personalRecordRepository.save(record);
    }

    private boolean qualifies(BigDecimal actualDistanceKm, DistanceLabel label) {
        BigDecimal target = label.targetDistanceKm();
        if (target == null || actualDistanceKm == null) {
            return false;
        }
        BigDecimal tolerance = target.multiply(TOLERANCE_RATIO).max(MINIMUM_TOLERANCE_KM);
        return actualDistanceKm.subtract(target).abs().compareTo(tolerance) <= 0;
    }

    private PersonalRecordResponse toResponse(PersonalRecord record, CompletedWorkout workout) {
        return new PersonalRecordResponse(
            record.getId(),
            record.getDistanceLabel(),
            record.getDistanceLabel().targetDistanceKm(),
            workout.getDistanceKm(),
            record.getTimeSeconds(),
            record.getAchievedOn(),
            record.getCompletedWorkoutId()
        );
    }
}
