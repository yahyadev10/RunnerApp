package com.pacepilot.performance;

import com.pacepilot.performance.dto.PerformanceInsightResponse;
import com.pacepilot.performance.dto.PerformanceSummaryResponse;
import com.pacepilot.performance.dto.PerformanceTrendsResponse;
import com.pacepilot.performance.dto.PersonalRecordResponse;
import com.pacepilot.performance.dto.PreviousPeriodResponse;
import com.pacepilot.performance.dto.TrendPointResponse;
import com.pacepilot.performance.dto.WorkoutComparisonResponse;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PerformanceService {

    private final CompletedWorkoutRepository completedWorkoutRepository;
    private final PlannedWorkoutRepository plannedWorkoutRepository;
    private final WorkoutFeedbackRepository feedbackRepository;
    private final PerformanceMetricService metricService;
    private final PersonalRecordService personalRecordService;

    public PerformanceService(CompletedWorkoutRepository completedWorkoutRepository,
                              PlannedWorkoutRepository plannedWorkoutRepository,
                              WorkoutFeedbackRepository feedbackRepository,
                              PerformanceMetricService metricService,
                              PersonalRecordService personalRecordService) {
        this.completedWorkoutRepository = completedWorkoutRepository;
        this.plannedWorkoutRepository = plannedWorkoutRepository;
        this.feedbackRepository = feedbackRepository;
        this.metricService = metricService;
        this.personalRecordService = personalRecordService;
    }

    public PerformanceSummaryResponse summary(User user, PerformanceRange range) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate from = resolveFrom(user, range, today);
        List<CompletedWorkout> workouts = workouts(user, from, today);
        List<PlannedWorkout> planned = plannedWorkouts(user, from, today);
        metricService.refreshWeeks(user, from, today);

        BigDecimal totalDistance = workouts.stream()
            .map(CompletedWorkout::getDistanceKm)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        long totalDuration = workouts.stream()
            .mapToLong(CompletedWorkout::getDurationSeconds)
            .sum();
        BigDecimal longest = workouts.stream()
            .map(CompletedWorkout::getDistanceKm)
            .max(BigDecimal::compareTo)
            .orElse(BigDecimal.ZERO);
        Integer avgPace = weightedPace(totalDistance, totalDuration);

        BigDecimal plannedDistance = planned.stream()
            .map(PlannedWorkout::getPlannedDistanceKm)
            .filter(value -> value != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        int completedPlanned = (int) planned.stream()
            .filter(workout -> workout.getStatus() == WorkoutStatus.COMPLETED)
            .count();
        BigDecimal consistency = planned.isEmpty()
            ? null
            : percentage(completedPlanned, planned.size());
        BigDecimal distanceCompletion = plannedDistance.signum() > 0
            ? percentage(totalDistance, plannedDistance)
            : null;

        List<WorkoutFeedback> feedback = workouts.stream()
            .map(workout -> feedbackRepository.findByCompletedWorkout_Id(workout.getId())
                .orElse(null))
            .filter(value -> value != null)
            .toList();
        Integer avgRpe = average(feedback.stream().map(WorkoutFeedback::getRpe).toList());
        Integer avgTiredness = average(feedback.stream()
            .map(WorkoutFeedback::getTiredness)
            .filter(value -> value != null)
            .toList());
        Integer avgRecovery = average(feedback.stream()
            .map(WorkoutFeedback::getRecovery)
            .filter(value -> value != null)
            .toList());
        int painReports = (int) feedback.stream()
            .filter(value -> Boolean.TRUE.equals(value.getPain()))
            .count();

        PreviousPeriodResponse previous = previousPeriod(user, range, from, today,
            totalDistance, avgPace);
        List<WorkoutComparisonResponse> comparisons = comparisons(workouts);
        List<PersonalRecordResponse> records = personalRecordService.refresh(user);
        List<PerformanceInsightResponse> insights = insights(
            workouts.size(), totalDistance, avgPace, planned.size(), consistency,
            avgRpe, avgRecovery, painReports, previous, records, from
        );

        BigDecimal weekDistance = distanceBetween(user,
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), today);
        BigDecimal monthDistance = distanceBetween(user, today.withDayOfMonth(1), today);

        return new PerformanceSummaryResponse(
            range.apiValue(),
            from,
            today,
            workouts.size(),
            scaleDistance(totalDistance),
            totalDuration,
            avgPace,
            scaleDistance(longest),
            scaleDistance(weekDistance),
            scaleDistance(monthDistance),
            planned.size(),
            completedPlanned,
            scaleDistance(plannedDistance),
            distanceCompletion,
            consistency,
            avgRpe,
            avgTiredness,
            avgRecovery,
            painReports,
            previous,
            comparisons,
            records,
            insights
        );
    }

    public PerformanceTrendsResponse trends(User user, PerformanceRange range) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate from = resolveFrom(user, range, today);
        List<CompletedWorkout> workouts = workouts(user, from, today);
        List<PlannedWorkout> planned = plannedWorkouts(user, from, today);
        metricService.refreshWeeks(user, from, today);
        TrendGranularity granularity = granularity(range);

        List<TrendPointResponse> points = new ArrayList<>();
        LocalDate periodStart = bucketStart(from, granularity);
        while (!periodStart.isAfter(today)) {
            LocalDate periodEnd = bucketEnd(periodStart, granularity);
            LocalDate visibleEnd = periodEnd.isAfter(today) ? today : periodEnd;
            LocalDate start = periodStart;
            LocalDate end = visibleEnd;

            List<CompletedWorkout> periodWorkouts = workouts.stream()
                .filter(workout -> !workoutDate(workout).isBefore(start)
                    && !workoutDate(workout).isAfter(end))
                .toList();
            List<PlannedWorkout> periodPlanned = planned.stream()
                .filter(workout -> !workout.getScheduledDate().isBefore(start)
                    && !workout.getScheduledDate().isAfter(end))
                .toList();

            BigDecimal distance = periodWorkouts.stream()
                .map(CompletedWorkout::getDistanceKm)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            long duration = periodWorkouts.stream()
                .mapToLong(CompletedWorkout::getDurationSeconds)
                .sum();
            BigDecimal plannedDistance = periodPlanned.stream()
                .map(PlannedWorkout::getPlannedDistanceKm)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            int completed = (int) periodPlanned.stream()
                .filter(workout -> workout.getStatus() == WorkoutStatus.COMPLETED)
                .count();

            points.add(new TrendPointResponse(
                periodStart,
                visibleEnd,
                periodWorkouts.size(),
                scaleDistance(distance),
                duration,
                weightedPace(distance, duration),
                periodPlanned.size(),
                completed,
                scaleDistance(plannedDistance)
            ));

            periodStart = nextBucket(periodStart, granularity);
        }

        return new PerformanceTrendsResponse(
            range.apiValue(), from, today, granularity, points);
    }

    public List<PersonalRecordResponse> personalRecords(User user) {
        return personalRecordService.refresh(user);
    }

    private LocalDate resolveFrom(User user, PerformanceRange range, LocalDate today) {
        if (!range.isAllTime()) {
            return range.startDate(today);
        }
        return completedWorkoutRepository.findByUser_IdOrderByStartedAtAsc(user.getId())
            .stream()
            .findFirst()
            .map(this::workoutDate)
            .orElse(today);
    }

    private List<CompletedWorkout> workouts(User user, LocalDate from, LocalDate to) {
        return completedWorkoutRepository
            .findByUser_IdAndStartedAtBetweenOrderByStartedAtAsc(
                user.getId(), startOfDay(from), endOfDay(to));
    }

    private List<PlannedWorkout> plannedWorkouts(User user, LocalDate from, LocalDate to) {
        return plannedWorkoutRepository
            .findByTrainingWeek_TrainingPlan_User_IdAndTrainingWeek_TrainingPlan_StatusAndScheduledDateBetweenOrderByScheduledDateAsc(
                user.getId(), PlanStatus.ACTIVE, from, to)
            .stream()
            .filter(workout -> workout.getWorkoutType() != WorkoutType.REST_DAY)
            .toList();
    }

    private PreviousPeriodResponse previousPeriod(User user, PerformanceRange range,
                                                  LocalDate from, LocalDate today,
                                                  BigDecimal currentDistance,
                                                  Integer currentPace) {
        if (range.isAllTime()) {
            return new PreviousPeriodResponse(0, BigDecimal.ZERO, null, null, null);
        }
        long days = today.toEpochDay() - from.toEpochDay() + 1;
        LocalDate previousTo = from.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(days - 1);
        List<CompletedWorkout> previous = workouts(user, previousFrom, previousTo);
        BigDecimal previousDistance = previous.stream()
            .map(CompletedWorkout::getDistanceKm)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        long previousDuration = previous.stream()
            .mapToLong(CompletedWorkout::getDurationSeconds)
            .sum();
        Integer previousPace = weightedPace(previousDistance, previousDuration);
        BigDecimal distanceChange = previousDistance.signum() > 0
            ? currentDistance.subtract(previousDistance)
                .multiply(BigDecimal.valueOf(100))
                .divide(previousDistance, 1, RoundingMode.HALF_UP)
            : null;
        Integer paceChange = currentPace != null && previousPace != null
            ? currentPace - previousPace
            : null;
        return new PreviousPeriodResponse(
            previous.size(),
            scaleDistance(previousDistance),
            previousPace,
            distanceChange,
            paceChange
        );
    }

    private List<WorkoutComparisonResponse> comparisons(List<CompletedWorkout> workouts) {
        return workouts.stream()
            .filter(workout -> workout.getPlannedWorkout() != null)
            .sorted(Comparator.comparing(CompletedWorkout::getStartedAt).reversed())
            .limit(5)
            .map(workout -> {
                PlannedWorkout planned = workout.getPlannedWorkout();
                Integer plannedPace = plannedPace(planned);
                Integer paceDelta = plannedPace != null
                    && workout.getAvgPaceSecPerKm() != null
                    ? workout.getAvgPaceSecPerKm() - plannedPace
                    : null;
                BigDecimal distanceDelta = planned.getPlannedDistanceKm() == null
                    ? null
                    : workout.getDistanceKm().subtract(planned.getPlannedDistanceKm());
                Integer rpe = feedbackRepository
                    .findByCompletedWorkout_Id(workout.getId())
                    .map(WorkoutFeedback::getRpe)
                    .orElse(null);
                return new WorkoutComparisonResponse(
                    workout.getId(),
                    planned.getId(),
                    workoutDate(workout),
                    planned.getWorkoutType().name(),
                    planned.getPlannedDistanceKm(),
                    workout.getDistanceKm(),
                    plannedPace,
                    workout.getAvgPaceSecPerKm(),
                    paceDelta,
                    distanceDelta,
                    rpe
                );
            })
            .toList();
    }

    private List<PerformanceInsightResponse> insights(int runCount, BigDecimal distance,
                                                       Integer avgPace, int plannedCount,
                                                       BigDecimal consistency, Integer avgRpe,
                                                       Integer avgRecovery, int painReports,
                                                       PreviousPeriodResponse previous,
                                                       List<PersonalRecordResponse> records,
                                                       LocalDate from) {
        List<ScoredInsight> scored = new ArrayList<>();
        if (runCount == 0) {
            scored.add(new ScoredInsight(10, new PerformanceInsightResponse(
                "NO_ACTIVITY",
                InsightTone.INFO,
                "No runs in this period",
                "Log a workout or choose a wider period to unlock performance analysis."
            )));
        }
        if (painReports > 0) {
            scored.add(new ScoredInsight(100, new PerformanceInsightResponse(
                "PAIN_REPORTED",
                InsightTone.WARNING,
                "Pain was reported",
                painReports + " workout" + (painReports == 1 ? "" : "s")
                    + " included pain feedback. Keep the next session easy and reassess before intensity."
            )));
        }
        if (avgRpe != null && avgRpe >= 8) {
            scored.add(new ScoredInsight(95, new PerformanceInsightResponse(
                "HIGH_RPE",
                InsightTone.WARNING,
                "High perceived effort",
                "Average RPE is " + avgRpe + "/10 in this period. Prioritize recovery before adding load."
            )));
        } else if (avgRecovery != null && avgRecovery <= 3) {
            scored.add(new ScoredInsight(90, new PerformanceInsightResponse(
                "LOW_RECOVERY",
                InsightTone.WARNING,
                "Recovery is low",
                "Average recovery is " + avgRecovery + "/10 in this period. Keep the next sessions controlled."
            )));
        }

        List<PersonalRecordResponse> newRecords = records.stream()
            .filter(record -> record.achievedOn() != null
                && !record.achievedOn().isBefore(from))
            .toList();
        if (!newRecords.isEmpty()) {
            PersonalRecordResponse record = newRecords.get(0);
            scored.add(new ScoredInsight(85, new PerformanceInsightResponse(
                "PERSONAL_RECORD",
                InsightTone.POSITIVE,
                "New personal record",
                "You recorded " + formatRecord(record) + " in this period."
            )));
        }

        if (plannedCount >= 3 && consistency != null) {
            if (consistency.compareTo(BigDecimal.valueOf(80)) >= 0) {
                scored.add(new ScoredInsight(80, new PerformanceInsightResponse(
                    "HIGH_CONSISTENCY",
                    InsightTone.POSITIVE,
                    "Strong plan consistency",
                    "You completed " + consistency.stripTrailingZeros().toPlainString()
                        + "% of planned sessions in this period."
                )));
            } else if (consistency.compareTo(BigDecimal.valueOf(50)) < 0) {
                scored.add(new ScoredInsight(75, new PerformanceInsightResponse(
                    "LOW_CONSISTENCY",
                    InsightTone.WARNING,
                    "Plan adherence is low",
                    "You completed " + consistency.stripTrailingZeros().toPlainString()
                        + "% of planned sessions. Choose the next session that fits your availability."
                )));
            }
        }

        if (previous.paceChangeSecPerKm() != null && avgPace != null) {
            if (previous.paceChangeSecPerKm() <= -5) {
                scored.add(new ScoredInsight(70, new PerformanceInsightResponse(
                    "PACE_IMPROVING",
                    InsightTone.POSITIVE,
                    "Pace is trending faster",
                    "Your average pace improved by "
                        + Math.abs(previous.paceChangeSecPerKm())
                        + " sec/km versus the previous period."
                )));
            } else if (previous.paceChangeSecPerKm() >= 10) {
                scored.add(new ScoredInsight(45, new PerformanceInsightResponse(
                    "PACE_SLOWER",
                    InsightTone.INFO,
                    "Pace is more conservative",
                    "Your average pace is " + previous.paceChangeSecPerKm()
                        + " sec/km slower than the previous period."
                )));
            }
        }

        if (previous.distanceChangePct() != null) {
            if (previous.distanceChangePct().compareTo(BigDecimal.valueOf(20)) >= 0) {
                scored.add(new ScoredInsight(60, new PerformanceInsightResponse(
                    "VOLUME_UP",
                    InsightTone.INFO,
                    "Training volume is up",
                    "Distance increased by " + previous.distanceChangePct().stripTrailingZeros()
                        .toPlainString() + "% versus the previous period."
                )));
            } else if (previous.distanceChangePct().compareTo(BigDecimal.valueOf(-20)) <= 0) {
                scored.add(new ScoredInsight(40, new PerformanceInsightResponse(
                    "VOLUME_DOWN",
                    InsightTone.INFO,
                    "Training volume is lower",
                    "Distance decreased by " + previous.distanceChangePct().abs()
                        .stripTrailingZeros().toPlainString()
                        + "% versus the previous period."
                )));
            }
        }

        List<PerformanceInsightResponse> insights = scored.stream()
            .sorted(Comparator.comparingInt(ScoredInsight::priority).reversed())
            .limit(3)
            .map(ScoredInsight::insight)
            .toList();
        if (insights.isEmpty() && runCount > 0) {
            return List.of(new PerformanceInsightResponse(
                "BUILDING",
                InsightTone.INFO,
                "Training data is building",
                "Keep recording workouts and feedback to unlock pace and consistency trends."
            ));
        }
        return insights;
    }

    private BigDecimal distanceBetween(User user, LocalDate from, LocalDate to) {
        return workouts(user, from, to).stream()
            .map(CompletedWorkout::getDistanceKm)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Integer weightedPace(BigDecimal distance, long durationSeconds) {
        if (distance == null || distance.signum() <= 0 || durationSeconds <= 0) {
            return null;
        }
        return (int) Math.round(durationSeconds / distance.doubleValue());
    }

    private Integer average(List<Integer> values) {
        if (values.isEmpty()) {
            return null;
        }
        double average = values.stream().mapToInt(Integer::intValue).average().orElse(0);
        return (int) Math.round(average);
    }

    private BigDecimal percentage(long numerator, long denominator) {
        if (denominator <= 0) {
            return null;
        }
        return BigDecimal.valueOf(numerator)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(denominator), 1, RoundingMode.HALF_UP);
    }

    private BigDecimal percentage(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.signum() <= 0) {
            return null;
        }
        return numerator.multiply(BigDecimal.valueOf(100))
            .divide(denominator, 1, RoundingMode.HALF_UP);
    }

    private BigDecimal scaleDistance(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private Integer plannedPace(PlannedWorkout planned) {
        Integer min = planned.getTargetPaceMinSecPerKm();
        Integer max = planned.getTargetPaceMaxSecPerKm();
        if (min == null && max == null) {
            return null;
        }
        if (min == null) {
            return max;
        }
        if (max == null) {
            return min;
        }
        return Math.round((min + max) / 2.0f);
    }

    private String formatRecord(PersonalRecordResponse record) {
        return switch (record.distanceLabel()) {
            case ONE_K -> "a 1K best of " + formatTime(record.timeSeconds());
            case FIVE_K -> "a 5K best of " + formatTime(record.timeSeconds());
            case TEN_K -> "a 10K best of " + formatTime(record.timeSeconds());
            case HALF_MARATHON -> "a half marathon best of " + formatTime(record.timeSeconds());
            case MARATHON -> "a marathon best of " + formatTime(record.timeSeconds());
            case OTHER -> "a personal best of " + formatTime(record.timeSeconds());
        };
    }

    private String formatTime(int seconds) {
        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int remainder = seconds % 60;
        if (hours > 0) {
            return hours + "h " + String.format("%02d", minutes)
                + "m " + String.format("%02d", remainder) + "s";
        }
        return minutes + "m " + String.format("%02d", remainder) + "s";
    }

    private TrendGranularity granularity(PerformanceRange range) {
        return switch (range) {
            case SEVEN_DAYS -> TrendGranularity.DAY;
            case SIX_MONTHS, ALL_TIME -> TrendGranularity.MONTH;
            case THIRTY_DAYS, THREE_MONTHS -> TrendGranularity.WEEK;
        };
    }

    private LocalDate bucketStart(LocalDate date, TrendGranularity granularity) {
        return switch (granularity) {
            case DAY -> date;
            case WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> date.withDayOfMonth(1);
        };
    }

    private LocalDate bucketEnd(LocalDate start, TrendGranularity granularity) {
        return switch (granularity) {
            case DAY -> start;
            case WEEK -> start.plusDays(6);
            case MONTH -> start.with(TemporalAdjusters.lastDayOfMonth());
        };
    }

    private LocalDate nextBucket(LocalDate start, TrendGranularity granularity) {
        return switch (granularity) {
            case DAY -> start.plusDays(1);
            case WEEK -> start.plusWeeks(1);
            case MONTH -> start.plusMonths(1);
        };
    }

    private LocalDate workoutDate(CompletedWorkout workout) {
        return workout.getStartedAt().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant endOfDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1);
    }

    private record ScoredInsight(int priority, PerformanceInsightResponse insight) {
    }
}
