package com.pacepilot.performance;

import com.pacepilot.training.PlanStatus;
import com.pacepilot.training.PlannedWorkout;
import com.pacepilot.training.PlannedWorkoutRepository;
import com.pacepilot.training.WorkoutStatus;
import com.pacepilot.training.WorkoutType;
import com.pacepilot.user.User;
import com.pacepilot.workout.CompletedWorkout;
import com.pacepilot.workout.CompletedWorkoutRepository;
import com.pacepilot.workout.WorkoutFeedback;
import com.pacepilot.workout.WorkoutFeedbackRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PerformanceMetricService {

    private final PerformanceMetricRepository metricRepository;
    private final CompletedWorkoutRepository completedWorkoutRepository;
    private final PlannedWorkoutRepository plannedWorkoutRepository;
    private final WorkoutFeedbackRepository feedbackRepository;

    public PerformanceMetricService(PerformanceMetricRepository metricRepository,
                                    CompletedWorkoutRepository completedWorkoutRepository,
                                    PlannedWorkoutRepository plannedWorkoutRepository,
                                    WorkoutFeedbackRepository feedbackRepository) {
        this.metricRepository = metricRepository;
        this.completedWorkoutRepository = completedWorkoutRepository;
        this.plannedWorkoutRepository = plannedWorkoutRepository;
        this.feedbackRepository = feedbackRepository;
    }

    public void refreshWeeks(User user, LocalDate from, LocalDate to) {
        LocalDate weekStart = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        while (!weekStart.isAfter(to)) {
            LocalDate weekEnd = weekStart.plusDays(6);
            refreshWeek(user, weekStart, weekEnd);
            weekStart = weekStart.plusWeeks(1);
        }
    }

    private void refreshWeek(User user, LocalDate weekStart, LocalDate weekEnd) {
        List<CompletedWorkout> workouts = completedWorkoutRepository
            .findByUser_IdAndStartedAtBetweenOrderByStartedAtAsc(
                user.getId(),
                startOfDay(weekStart),
                endOfDay(weekEnd)
            );
        List<PlannedWorkout> planned = plannedWorkoutRepository
            .findByTrainingWeek_TrainingPlan_User_IdAndTrainingWeek_TrainingPlan_StatusAndScheduledDateBetweenOrderByScheduledDateAsc(
                user.getId(), PlanStatus.ACTIVE, weekStart, weekEnd
            )
            .stream()
            .filter(workout -> workout.getWorkoutType() != WorkoutType.REST_DAY)
            .toList();

        if (workouts.isEmpty() && planned.isEmpty()) {
            return;
        }

        BigDecimal distance = BigDecimal.ZERO;
        long durationSeconds = 0;
        BigDecimal longest = BigDecimal.ZERO;
        BigDecimal trainingLoad = BigDecimal.ZERO;

        for (CompletedWorkout workout : workouts) {
            distance = distance.add(workout.getDistanceKm());
            durationSeconds += workout.getDurationSeconds();
            longest = longest.max(workout.getDistanceKm());
            WorkoutFeedback feedback = feedbackRepository
                .findByCompletedWorkout_Id(workout.getId())
                .orElse(null);
            if (feedback != null) {
                trainingLoad = trainingLoad.add(
                    BigDecimal.valueOf(workout.getDurationSeconds())
                        .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(feedback.getRpe()))
                );
            }
        }

        Integer averagePace = durationSeconds > 0 && distance.signum() > 0
            ? (int) Math.round(durationSeconds / distance.doubleValue())
            : null;
        long completedPlanned = planned.stream()
            .filter(workout -> workout.getStatus() == WorkoutStatus.COMPLETED)
            .count();
        BigDecimal consistency = planned.isEmpty()
            ? null
            : BigDecimal.valueOf(completedPlanned)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(planned.size()), 2, RoundingMode.HALF_UP);

        PerformanceMetric metric = metricRepository
            .findByUser_IdAndMetricDate(user.getId(), weekStart)
            .orElseGet(() -> {
                PerformanceMetric created = new PerformanceMetric();
                created.setUser(user);
                created.setMetricDate(weekStart);
                return created;
            });
        metric.setWeeklyDistanceKm(distance.setScale(2, RoundingMode.HALF_UP));
        metric.setAvgPaceSecPerKm(averagePace);
        metric.setLongestRunKm(longest.setScale(2, RoundingMode.HALF_UP));
        metric.setConsistencyPct(consistency);
        metric.setTrainingLoad(trainingLoad.setScale(2, RoundingMode.HALF_UP));
        metricRepository.save(metric);
    }

    private Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant endOfDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1);
    }
}
