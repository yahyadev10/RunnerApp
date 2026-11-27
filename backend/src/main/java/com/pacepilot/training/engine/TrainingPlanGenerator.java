package com.pacepilot.training.engine;

import com.pacepilot.onboarding.ExperienceLevel;
import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.onboarding.RecoveryStatus;
import com.pacepilot.performance.DistanceLabel;
import com.pacepilot.training.TrainingPhase;
import com.pacepilot.training.WorkoutIntensity;
import com.pacepilot.training.WorkoutType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class TrainingPlanGenerator {

    private static final Map<ObjectiveType, Integer> OBJECTIVE_PRIORITY = Map.ofEntries(
        Map.entry(ObjectiveType.RACE_MARATHON, 0),
        Map.entry(ObjectiveType.RACE_HALF_MARATHON, 1),
        Map.entry(ObjectiveType.RACE_10K, 2),
        Map.entry(ObjectiveType.RACE_5K, 3),
        Map.entry(ObjectiveType.BREAK_RECORD, 4),
        Map.entry(ObjectiveType.IMPROVE_PACE, 5),
        Map.entry(ObjectiveType.INCREASE_DISTANCE, 6),
        Map.entry(ObjectiveType.RUN_FASTER, 7),
        Map.entry(ObjectiveType.IMPROVE_ENDURANCE, 8),
        Map.entry(ObjectiveType.RETURN_TO_RUNNING, 9),
        Map.entry(ObjectiveType.START_RUNNING, 10)
    );

    private static final Map<DayOfWeek, Integer> QUALITY_DAY_PRIORITY = Map.of(
        DayOfWeek.TUESDAY, 1,
        DayOfWeek.THURSDAY, 2,
        DayOfWeek.WEDNESDAY, 3,
        DayOfWeek.FRIDAY, 4,
        DayOfWeek.MONDAY, 5,
        DayOfWeek.SATURDAY, 6,
        DayOfWeek.SUNDAY, 7
    );

    public GeneratedPlan generate(RunnerPlanInput input, LocalDate today) {
        validate(input);

        ObjectiveType objective = selectObjective(input);
        double raceDistance = raceDistance(objective);
        LocalDate raceDate = raceDistance > 0 ? input.targetRaceDate() : null;
        if (raceDistance > 0 && raceDate == null) {
            throw new IllegalArgumentException("A target race date is required for a race objective");
        }
        if (raceDate != null && !raceDate.isAfter(today)) {
            throw new IllegalArgumentException("The target race date must be in the future");
        }

        LocalDate startDate = startDate(today, raceDate);
        int totalWeeks = totalWeeks(objective, raceDate, startDate);
        LocalDate endDate = startDate.plusWeeks(totalWeeks).minusDays(1);

        PaceProfile pace = paceProfile(input, objective, raceDistance);
        double baseWeekly = baseWeeklyKm(input, pace);
        double growth = growthRate(input);
        double maxMultiplier = maxMultiplier(input);
        int capacitySessions = Math.max(1, input.trainingDays().size());
        double capacityKm = input.maxSessionMinutes() == null
            ? Double.MAX_VALUE
            : capacitySessions * input.maxSessionMinutes() * 60.0 / pace.easyMax();
        int taperWeeks = raceDate == null ? 1 : (totalWeeks >= 10 ? 2 : 1);

        List<GeneratedPlan.GeneratedWeek> weeks = new ArrayList<>();
        double weeklyTarget = baseWeekly;
        double peak = baseWeekly;

        for (int week = 1; week <= totalWeeks; week++) {
            TrainingPhase phase = phaseFor(week, totalWeeks, raceDate != null, taperWeeks);
            LocalDate weekStart = startDate.plusWeeks(week - 1);
            LocalDate weekEnd = weekStart.plusDays(6);
            boolean raceWeek = raceDate != null
                && !raceDate.isBefore(weekStart)
                && !raceDate.isAfter(weekEnd);

            if (phase == TrainingPhase.RECOVERY) {
                weeklyTarget = weeklyTarget * 0.75;
            } else if (phase == TrainingPhase.TAPERING) {
                weeklyTarget = peak * (week == totalWeeks ? 0.55 : 0.72);
            } else {
                double factor = week == 1 ? 0.95 : 1.0 + growth;
                weeklyTarget = weeklyTarget * factor;
                peak = Math.max(peak, weeklyTarget);
            }
            weeklyTarget = Math.min(weeklyTarget, baseWeekly * maxMultiplier);
            weeklyTarget = Math.min(weeklyTarget, capacityKm);

            List<GeneratedPlan.GeneratedWorkout> workouts = raceWeek
                ? buildRaceWeek(input, pace, phase, week, weekStart, raceDate, raceDistance, peak)
                : buildTrainingWeek(input, pace, objective, phase, week, weekStart, weeklyTarget);

            BigDecimal actualDistance = workouts.stream()
                .map(GeneratedPlan.GeneratedWorkout::plannedDistanceKm)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(1, RoundingMode.HALF_UP);
            int targetSessions = (int) workouts.stream()
                .filter(workout -> workout.workoutType() != WorkoutType.REST_DAY)
                .count();

            weeks.add(new GeneratedPlan.GeneratedWeek(
                week,
                weekStart,
                weekEnd,
                phase,
                actualDistance,
                targetSessions,
                workouts
            ));
        }

        BigDecimal weeklyMileageTarget = weeks.stream()
            .map(GeneratedPlan.GeneratedWeek::targetDistanceKm)
            .max(Comparator.naturalOrder())
            .orElse(BigDecimal.ZERO);

        return new GeneratedPlan(
            objective,
            startDate,
            endDate,
            totalWeeks,
            weeklyMileageTarget.setScale(1, RoundingMode.HALF_UP),
            weeks
        );
    }

    private List<GeneratedPlan.GeneratedWorkout> buildTrainingWeek(
        RunnerPlanInput input,
        PaceProfile pace,
        ObjectiveType objective,
        TrainingPhase phase,
        int week,
        LocalDate weekStart,
        double weeklyTarget
    ) {
        List<DayOfWeek> days = effectiveDays(input, phase);
        DayOfWeek longDay = chooseLongDay(days);
        boolean qualityAllowed = qualityAllowed(input, objective, phase);
        SessionShape shape = shapeFor(days.size(), qualityAllowed);
        List<DayOfWeek> ordered = days.stream()
            .filter(day -> day != longDay)
            .sorted(Comparator.comparingInt(day -> QUALITY_DAY_PRIORITY.getOrDefault(day, 99)))
            .toList();

        Map<DayOfWeek, WorkoutType> sessions = new LinkedHashMap<>();
        sessions.put(longDay, WorkoutType.LONG_RUN);

        int index = 0;
        for (int quality = 0; quality < shape.quality() && index < ordered.size(); quality++) {
            sessions.put(ordered.get(index++),
                qualityType(quality, phase, objective, week));
        }
        for (int easy = 0; easy < shape.easy() && index < ordered.size(); easy++) {
            sessions.put(ordered.get(index++), WorkoutType.EASY_RUN);
        }
        for (int cross = 0; cross < shape.cross() && index < ordered.size(); cross++) {
            sessions.put(ordered.get(index++), WorkoutType.CROSS_TRAINING);
        }

        int runningSessions = (int) sessions.values().stream()
            .filter(type -> type != WorkoutType.CROSS_TRAINING)
            .count();
        double longShare = longShare(shape);
        double qualityShare = shape.quality() > 0 ? 0.20 : 0.0;
        double easyPool = Math.max(0.0, 1.0 - longShare - qualityShare * shape.quality());
        double easyShare = shape.easy() > 0 ? easyPool / shape.easy() : 0.0;

        double maxSessionKm = input.maxSessionMinutes() == null
            ? Double.MAX_VALUE
            : input.maxSessionMinutes() * 60.0 / pace.easyMax();
        double longKm = Math.min(weeklyTarget * longShare, maxSessionKm);
        double qualityKm = Math.min(weeklyTarget * qualityShare,
            maxSessionKm * 0.85);
        double easyKm = Math.min(weeklyTarget * easyShare, maxSessionKm);

        List<GeneratedPlan.GeneratedWorkout> workouts = new ArrayList<>();
        for (int day = 0; day < 7; day++) {
            LocalDate date = weekStart.plusDays(day);
            WorkoutType type = sessions.get(date.getDayOfWeek());
            if (type == null) {
                workouts.add(restWorkout(date));
                continue;
            }
            if (type == WorkoutType.CROSS_TRAINING) {
                workouts.add(crossTrainingWorkout(input, date));
                continue;
            }
            double km = switch (type) {
                case LONG_RUN -> Math.max(2.0, longKm);
                case EASY_RUN -> Math.max(1.0, easyKm);
                case RECOVERY_RUN -> Math.max(1.0, easyKm * 0.85);
                default -> Math.max(1.0, qualityKm);
            };
            workouts.add(runningWorkout(input, pace, phase, type, date, km, weeklyTarget,
                runningSessions, objective));
        }
        return workouts;
    }

    private List<GeneratedPlan.GeneratedWorkout> buildRaceWeek(
        RunnerPlanInput input,
        PaceProfile pace,
        TrainingPhase phase,
        int week,
        LocalDate weekStart,
        LocalDate raceDate,
        double raceDistance,
        double peak
    ) {
        List<DayOfWeek> available = input.trainingDays().stream()
            .filter(day -> !dateFor(weekStart, day).equals(raceDate))
            .sorted(Comparator.comparingInt(day -> QUALITY_DAY_PRIORITY.getOrDefault(day, 99)))
            .limit(2)
            .toList();
        double easyKm = Math.max(2.0, Math.min(5.0, peak * 0.08));
        double raceWeekTarget = easyKm * available.size() + raceDistance;
        int raceWeekSessions = available.size() + 1;

        Map<LocalDate, GeneratedPlan.GeneratedWorkout> byDate = new LinkedHashMap<>();
        for (DayOfWeek day : available) {
            LocalDate date = dateFor(weekStart, day);
            byDate.put(date, runningWorkout(input, pace, phase, WorkoutType.EASY_RUN, date,
                easyKm, raceWeekTarget, raceWeekSessions, null));
        }
        byDate.put(raceDate, raceWorkout(input, pace, raceDate, raceDistance));

        List<GeneratedPlan.GeneratedWorkout> workouts = new ArrayList<>();
        for (int day = 0; day < 7; day++) {
            LocalDate date = weekStart.plusDays(day);
            workouts.add(byDate.getOrDefault(date, restWorkout(date)));
        }
        return workouts;
    }

    private GeneratedPlan.GeneratedWorkout runningWorkout(
        RunnerPlanInput input,
        PaceProfile pace,
        TrainingPhase phase,
        WorkoutType type,
        LocalDate date,
        double km,
        double weeklyTarget,
        int runningSessions,
        ObjectiveType objective
    ) {
        int distanceMeters = (int) Math.round(km * 1000.0);
        Integer[] range = paceRange(type, pace);
        Integer duration = null;
        if (range != null) {
            duration = estimatedDurationSeconds(type, km, range, pace);
            if (input.maxSessionMinutes() != null && type != WorkoutType.RACE) {
                duration = Math.min(duration, input.maxSessionMinutes() * 60);
            }
        }

        String paceText = range == null ? "an easy effort" : formatRange(range[0], range[1]);
        String distanceText = formatKm(km);
        String main = mainInstructions(type, distanceMeters, distanceText, paceText,
            input.experienceLevel(), objective);

        return new GeneratedPlan.GeneratedWorkout(
            date,
            type,
            BigDecimal.valueOf(km).setScale(1, RoundingMode.HALF_UP),
            duration,
            range == null ? null : range[0],
            range == null ? null : range[1],
            intensityFor(type),
            warmup(type),
            main,
            recoveryText(type),
            cooldown(type),
            purpose(type, objective),
            coachingExplanation(type, phase, weeklyTarget, input, runningSessions)
        );
    }

    private GeneratedPlan.GeneratedWorkout raceWorkout(
        RunnerPlanInput input,
        PaceProfile pace,
        LocalDate raceDate,
        double raceDistance
    ) {
        int racePace = input.targetTimeSeconds() == null
            ? (int) Math.round(pace.fiveKSeconds() * Math.pow(raceDistance / 5.0, 1.06)
                / raceDistance)
            : (int) Math.round(input.targetTimeSeconds() / raceDistance);
        int min = Math.max(1, racePace - 4);
        int max = Math.max(min, racePace + 4);
        int duration = input.targetTimeSeconds() == null
            ? (int) Math.round(raceDistance * racePace)
            : input.targetTimeSeconds();
        String distanceText = formatKm(raceDistance);
        String paceText = formatRange(min, max);

        return new GeneratedPlan.GeneratedWorkout(
            raceDate,
            WorkoutType.RACE,
            BigDecimal.valueOf(raceDistance).setScale(1, RoundingMode.HALF_UP),
            duration,
            min,
            max,
            WorkoutIntensity.HARD,
            "15 min easy jog, 4 x 30 s at race pace with 60 s easy between, then 5 min dynamic drills.",
            "Race day: cover " + distanceText + " at " + paceText + ". Start controlled, settle into goal pace, and finish strong. Use the fuelling and hydration plan you practised.",
            "Walk or jog 10 min after the finish, then refuel within 30 min.",
            "10-15 min easy walk, gentle stretching and elevation if possible.",
            "Execute the goal race and turn the training block into a result.",
            "This race is the target of a " + input.experienceLevel().name().toLowerCase(Locale.ROOT)
                + " plan built from your personal records, weekly volume and availability."
        );
    }

    private GeneratedPlan.GeneratedWorkout crossTrainingWorkout(RunnerPlanInput input, LocalDate date) {
        int minutes = input.maxSessionMinutes() == null
            ? 45
            : Math.min(45, input.maxSessionMinutes());
        return new GeneratedPlan.GeneratedWorkout(
            date,
            WorkoutType.CROSS_TRAINING,
            null,
            minutes * 60,
            null,
            null,
            WorkoutIntensity.EASY,
            "5 min mobility and easy movement to raise your heart rate.",
            "Complete " + minutes + " min of low-impact cross-training (cycling, swimming or elliptical) at an easy effort, RPE 3-4/10. Keep it conversational.",
            null,
            "5 min easy stretching and breathing.",
            "Add aerobic volume without extra running impact.",
            "Cross-training supports your weekly volume while protecting your legs from repeated impact."
        );
    }

    private GeneratedPlan.GeneratedWorkout restWorkout(LocalDate date) {
        return new GeneratedPlan.GeneratedWorkout(
            date,
            WorkoutType.REST_DAY,
            null,
            null,
            null,
            null,
            WorkoutIntensity.REST,
            null,
            "Full rest or light mobility. No structured running today.",
            null,
            null,
            "Let the training adapt and restore before the next session.",
            "Rest is part of the plan. Skipping recovery would reduce the quality of your key sessions."
        );
    }

    private List<DayOfWeek> effectiveDays(RunnerPlanInput input, TrainingPhase phase) {
        List<DayOfWeek> days = input.trainingDays().stream()
            .distinct()
            .sorted()
            .collect(Collectors.toCollection(ArrayList::new));
        int max = input.activePain() ? 3 : 7;
        if (phase == TrainingPhase.RECOVERY || phase == TrainingPhase.TAPERING) {
            max = Math.min(max, 3);
        }
        DayOfWeek longDay = chooseLongDay(days);
        while (days.size() > max) {
            DayOfWeek removable = days.stream()
                .filter(day -> day != longDay)
                .findFirst()
                .orElse(days.get(days.size() - 1));
            days.remove(removable);
        }
        return days;
    }

    private DayOfWeek chooseLongDay(List<DayOfWeek> days) {
        if (days.contains(DayOfWeek.SATURDAY)) {
            return DayOfWeek.SATURDAY;
        }
        if (days.contains(DayOfWeek.SUNDAY)) {
            return DayOfWeek.SUNDAY;
        }
        return days.get(days.size() - 1);
    }

    private SessionShape shapeFor(int sessions, boolean qualityAllowed) {
        if (sessions <= 1) {
            return new SessionShape(0, 0, 0);
        }
        if (!qualityAllowed) {
            return new SessionShape(sessions - 1, 0, 0);
        }
        return switch (sessions) {
            case 2 -> new SessionShape(1, 0, 0);
            case 3 -> new SessionShape(1, 1, 0);
            case 4 -> new SessionShape(2, 1, 0);
            case 5 -> new SessionShape(2, 2, 0);
            case 6 -> new SessionShape(3, 2, 0);
            default -> new SessionShape(3, 2, 1);
        };
    }

    private static LocalDate dateFor(LocalDate weekStart, DayOfWeek day) {
        int offset = (day.getValue() - weekStart.getDayOfWeek().getValue() + 7) % 7;
        return weekStart.plusDays(offset);
    }

    private double longShare(SessionShape shape) {
        int running = shape.easy() + shape.quality() + 1;
        if (shape.quality() == 0) {
            if (running <= 2) {
                return 0.48;
            }
            if (running == 3) {
                return 0.40;
            }
            return 0.37;
        }
        if (running <= 3) {
            return 0.30;
        }
        if (running == 4) {
            return 0.32;
        }
        return 0.30;
    }

    private boolean qualityAllowed(RunnerPlanInput input, ObjectiveType objective,
                                   TrainingPhase phase) {
        if (input.activePain()
            || phase == TrainingPhase.RECOVERY
            || phase == TrainingPhase.TAPERING
            || objective == ObjectiveType.START_RUNNING
            || objective == ObjectiveType.RETURN_TO_RUNNING) {
            return false;
        }
        return input.experienceLevel() != null;
    }

    private WorkoutType qualityType(int index, TrainingPhase phase, ObjectiveType objective,
                                    int week) {
        if (phase == TrainingPhase.BASE_BUILDING) {
            return index == 0 ? WorkoutType.FARTLEK : WorkoutType.FARTLEK;
        }
        if (phase == TrainingPhase.DEVELOPMENT) {
            return index == 0 ? WorkoutType.TEMPO_RUN : WorkoutType.INTERVAL_TRAINING;
        }
        boolean enduranceFocus = objective == ObjectiveType.RACE_HALF_MARATHON
            || objective == ObjectiveType.RACE_MARATHON
            || objective == ObjectiveType.IMPROVE_ENDURANCE
            || objective == ObjectiveType.INCREASE_DISTANCE;
        if (enduranceFocus) {
            return index == 0 ? WorkoutType.THRESHOLD_TRAINING : WorkoutType.TEMPO_RUN;
        }
        if (index == 0) {
            return week % 2 == 0 ? WorkoutType.INTERVAL_TRAINING : WorkoutType.TEMPO_RUN;
        }
        return WorkoutType.THRESHOLD_TRAINING;
    }

    private Integer[] paceRange(WorkoutType type, PaceProfile pace) {
        return switch (type) {
            case EASY_RUN -> new Integer[] {pace.easyMin(), pace.easyMax()};
            case RECOVERY_RUN -> new Integer[] {pace.recoveryMin(), pace.recoveryMax()};
            case LONG_RUN -> new Integer[] {pace.longMin(), pace.longMax()};
            case TEMPO_RUN -> new Integer[] {pace.tempoMin(), pace.tempoMax()};
            case THRESHOLD_TRAINING -> new Integer[] {pace.thresholdMin(), pace.thresholdMax()};
            case INTERVAL_TRAINING -> new Integer[] {pace.intervalMin(), pace.intervalMax()};
            case FARTLEK -> new Integer[] {pace.tempoMin(), pace.tempoMax()};
            default -> null;
        };
    }

    private int estimatedDurationSeconds(WorkoutType type, double km, Integer[] range,
                                         PaceProfile pace) {
        double qualityPace = (range[0] + range[1]) / 2.0;
        double easyPace = (pace.easyMin() + pace.easyMax()) / 2.0;
        double blended = switch (type) {
            case INTERVAL_TRAINING -> qualityPace * 0.55 + easyPace * 0.45;
            case FARTLEK -> qualityPace * 0.5 + easyPace * 0.5;
            case TEMPO_RUN, THRESHOLD_TRAINING -> qualityPace * 0.7 + easyPace * 0.3;
            default -> qualityPace;
        };
        return (int) Math.round(km * blended);
    }

    private WorkoutIntensity intensityFor(WorkoutType type) {
        return switch (type) {
            case REST_DAY -> WorkoutIntensity.REST;
            case EASY_RUN, RECOVERY_RUN, LONG_RUN, CROSS_TRAINING -> WorkoutIntensity.EASY;
            case TEMPO_RUN, THRESHOLD_TRAINING, FARTLEK -> WorkoutIntensity.MODERATE;
            case INTERVAL_TRAINING, RACE -> WorkoutIntensity.HARD;
        };
    }

    private String mainInstructions(WorkoutType type, int distanceMeters, String distanceText,
                                    String paceText, ExperienceLevel experience,
                                    ObjectiveType objective) {
        return switch (type) {
            case EASY_RUN -> "Run " + distanceText + " at an easy, conversational pace ("
                + paceText + "). You should be able to speak in full sentences, RPE 3-4/10.";
            case RECOVERY_RUN -> "Run " + distanceText + " very easy (" + paceText
                + "), RPE 2-3/10. The goal is circulation and freshness, not fitness.";
            case LONG_RUN -> "Run " + distanceText + " steady at an easy pace (" + paceText
                + "), RPE 4-5/10. Keep the effort controlled and finish feeling you could continue.";
            case TEMPO_RUN -> "After the warm-up, run " + distanceText + " at tempo pace ("
                + paceText + "), RPE 6-7/10. Hold a smooth, controlled rhythm and relax your shoulders.";
            case THRESHOLD_TRAINING -> "After the warm-up, run " + distanceText
                + " at threshold pace (" + paceText + "), RPE 7/10. Keep it controlled, not maximal.";
            case INTERVAL_TRAINING -> intervalInstructions(distanceMeters, paceText, experience);
            case FARTLEK -> "After the warm-up, run " + distanceText
                + " as a fartlek: alternate 2 min at tempo effort with 2 min easy jog, RPE 6-7/10. "
                + "Stay relaxed and vary the terrain if possible.";
            case CROSS_TRAINING -> "Complete low-impact cross-training at an easy effort, RPE 3-4/10.";
            case REST_DAY -> "Full rest or light mobility. No structured running today.";
            case RACE -> "Race day: cover " + distanceText + " at " + paceText + ".";
        };
    }

    private String intervalInstructions(int distanceMeters, String paceText,
                                        ExperienceLevel experience) {
        int repMeters = experience == ExperienceLevel.ADVANCED ? 800
            : experience == ExperienceLevel.INTERMEDIATE ? 600 : 400;
        int mainMeters = Math.max(repMeters * 3, (int) Math.round(distanceMeters * 0.6));
        int reps = Math.max(3, Math.min(10, Math.round((float) mainMeters / repMeters)));
        int totalMeters = reps * repMeters;
        String totalText = totalMeters % 1000 == 0
            ? (totalMeters / 1000) + " km"
            : totalMeters + " m";
        return "After the warm-up, complete " + reps + " x " + repMeters + " m at "
            + paceText + " (RPE 8/10), with 90 s easy jog between reps (" + totalText
            + " of quality work). Finish with easy running to reach " + formatKm(distanceMeters / 1000.0) + ".";
    }

    private String warmup(WorkoutType type) {
        return switch (type) {
            case INTERVAL_TRAINING, TEMPO_RUN, THRESHOLD_TRAINING, FARTLEK, RACE ->
                "10-15 min easy jog, then 4 x 30 s strides with 60 s easy between.";
            case LONG_RUN, EASY_RUN, RECOVERY_RUN ->
                "5 min brisk walk, then 5 min very easy jog.";
            case CROSS_TRAINING -> "5 min mobility and easy movement.";
            case REST_DAY -> null;
        };
    }

    private String recoveryText(WorkoutType type) {
        return switch (type) {
            case INTERVAL_TRAINING -> "90 s easy jog between repetitions.";
            case TEMPO_RUN, THRESHOLD_TRAINING -> "2 min easy jog between tempo blocks if you split the effort.";
            case FARTLEK -> "Equal easy jog between fast segments.";
            case EASY_RUN, RECOVERY_RUN, LONG_RUN -> "Walk 60 s if breathing stops feeling controlled.";
            default -> null;
        };
    }

    private String cooldown(WorkoutType type) {
        return switch (type) {
            case RACE -> "10-15 min easy walk, refuel within 30 min.";
            case REST_DAY -> null;
            default -> "5-10 min easy walk or jog, then gentle stretching.";
        };
    }

    private String purpose(WorkoutType type, ObjectiveType objective) {
        return switch (type) {
            case EASY_RUN -> "Build aerobic volume while staying fresh for quality sessions.";
            case RECOVERY_RUN -> "Restore circulation and reduce accumulated fatigue.";
            case LONG_RUN -> "Develop endurance, fat oxidation and race-specific durability.";
            case TEMPO_RUN -> "Improve sustained pace and lactate clearance.";
            case THRESHOLD_TRAINING -> "Raise the pace you can hold comfortably hard.";
            case INTERVAL_TRAINING -> "Develop speed, running economy and VO2 max.";
            case FARTLEK -> "Add varied faster running without rigid interval pressure.";
            case CROSS_TRAINING -> "Add aerobic work with less impact stress.";
            case REST_DAY -> "Allow adaptation and recovery.";
            case RACE -> "Execute the target race for " + objective.name().toLowerCase(Locale.ROOT) + ".";
        };
    }

    private String coachingExplanation(WorkoutType type, TrainingPhase phase, double weeklyTarget,
                                       RunnerPlanInput input, int runningSessions) {
        String phaseText = switch (phase) {
            case BASE_BUILDING -> "base-building";
            case DEVELOPMENT -> "development";
            case SPECIFIC_PREPARATION -> "specific-preparation";
            case TAPERING -> "tapering";
            case RECOVERY -> "recovery";
        };
        String cap = input.maxSessionMinutes() == null
            ? "your available session time"
            : input.maxSessionMinutes() + " min";
        return "This is a " + phaseText + " week targeting " + formatKm(weeklyTarget)
            + " across " + runningSessions + " running sessions. The session is capped at "
            + cap + " and uses paces derived from your recorded personal bests or your "
            + input.experienceLevel().name().toLowerCase(Locale.ROOT) + " running history when no PR is available.";
    }

    private PaceProfile paceProfile(RunnerPlanInput input, ObjectiveType objective,
                                    double raceDistance) {
        Double fiveK = bestEquivalent5k(input.personalRecords());
        if (fiveK == null && input.targetTimeSeconds() != null && raceDistance > 0) {
            double goalPace = input.targetTimeSeconds() / raceDistance;
            double currentPace = goalPace * 1.10;
            fiveK = currentPace * raceDistance * Math.pow(5.0 / raceDistance, 1.06);
        }
        if (fiveK == null) {
            fiveK = switch (input.experienceLevel()) {
                case BEGINNER -> 2100.0;
                case INTERMEDIATE -> 1560.0;
                case ADVANCED -> 1140.0;
            };
        }
        double fiveKPace = fiveK / 5.0;
        int easyMin = round(fiveKPace * 1.28);
        int easyMax = round(fiveKPace * 1.38);
        int recoveryMin = easyMax + 20;
        int recoveryMax = easyMax + 45;
        int longMin = easyMin + 5;
        int longMax = easyMax + 20;
        int tempoMin = round(fiveKPace + 15);
        int tempoMax = round(fiveKPace + 25);
        int thresholdMin = round(fiveKPace + 8);
        int thresholdMax = round(fiveKPace + 16);
        int intervalMin = Math.max(1, round(fiveKPace - 12));
        int intervalMax = Math.max(intervalMin + 1, round(fiveKPace + 2));
        return new PaceProfile(fiveK, easyMin, Math.max(easyMin + 5, easyMax),
            recoveryMin, recoveryMax, longMin, longMax, tempoMin, tempoMax,
            thresholdMin, thresholdMax, intervalMin, intervalMax);
    }

    private Double bestEquivalent5k(List<RunnerPlanInput.PersonalRecordInput> records) {
        if (records == null || records.isEmpty()) {
            return null;
        }
        Double best = null;
        for (RunnerPlanInput.PersonalRecordInput record : records) {
            double distance = distance(record.distanceLabel());
            if (distance <= 0) {
                continue;
            }
            double equivalent = record.timeSeconds() * Math.pow(5.0 / distance, 1.06);
            if (best == null || equivalent < best) {
                best = equivalent;
            }
        }
        return best;
    }

    private double baseWeeklyKm(RunnerPlanInput input, PaceProfile pace) {
        double base;
        if (input.avgWeeklyDistanceKm() != null
            && input.avgWeeklyDistanceKm().doubleValue() > 0) {
            base = input.avgWeeklyDistanceKm().doubleValue();
        } else if (input.comfortableDistanceKm() != null
            && input.comfortableDistanceKm().doubleValue() > 0) {
            base = input.comfortableDistanceKm().doubleValue()
                * Math.max(1, input.trainingDays().size()) * 0.75;
        } else {
            int sessionMinutes = switch (input.experienceLevel()) {
                case BEGINNER -> 25;
                case INTERMEDIATE -> 40;
                case ADVANCED -> 50;
            };
            double midPace = (pace.easyMin() + pace.easyMax()) / 2.0;
            base = Math.max(1, input.trainingDays().size())
                * sessionMinutes * 60.0 / midPace;
        }
        if (input.fatigueLevel() != null && input.fatigueLevel() >= 8
            || input.recoveryStatus() == RecoveryStatus.POOR) {
            base *= 0.90;
        } else if (input.fatigueLevel() != null && input.fatigueLevel() >= 6
            || input.recoveryStatus() == RecoveryStatus.FAIR) {
            base *= 0.95;
        }
        if (input.activePain()) {
            base *= 0.85;
        }
        return Math.max(base, Math.max(1, input.trainingDays().size()) * 1.5);
    }

    private double growthRate(RunnerPlanInput input) {
        double growth = switch (input.experienceLevel()) {
            case BEGINNER -> 0.05;
            case INTERMEDIATE -> 0.07;
            case ADVANCED -> 0.08;
        };
        if (input.fatigueLevel() != null && input.fatigueLevel() >= 8
            || input.recoveryStatus() == RecoveryStatus.POOR) {
            growth -= 0.01;
        }
        return Math.max(0.03, growth);
    }

    private double maxMultiplier(RunnerPlanInput input) {
        double multiplier = switch (input.experienceLevel()) {
            case BEGINNER -> 1.35;
            case INTERMEDIATE -> 1.50;
            case ADVANCED -> 1.60;
        };
        if (input.fatigueLevel() != null && input.fatigueLevel() >= 8
            || input.recoveryStatus() == RecoveryStatus.POOR) {
            multiplier = Math.min(multiplier, 1.35);
        }
        return multiplier;
    }

    private TrainingPhase phaseFor(int week, int totalWeeks, boolean racePlan, int taperWeeks) {
        if (week > totalWeeks - taperWeeks) {
            return racePlan ? TrainingPhase.TAPERING : TrainingPhase.RECOVERY;
        }
        if (week % 4 == 0) {
            return TrainingPhase.RECOVERY;
        }
        int buildWeeks = totalWeeks - taperWeeks;
        int baseEnd = Math.max(1, (int) Math.round(buildWeeks * 0.33));
        int developmentEnd = Math.max(baseEnd + 1, (int) Math.round(buildWeeks * 0.66));
        if (week <= baseEnd) {
            return TrainingPhase.BASE_BUILDING;
        }
        if (week <= developmentEnd) {
            return TrainingPhase.DEVELOPMENT;
        }
        return TrainingPhase.SPECIFIC_PREPARATION;
    }

    private LocalDate startDate(LocalDate today, LocalDate raceDate) {
        LocalDate monday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        if (raceDate != null && raceDate.isBefore(monday)) {
            return today;
        }
        return monday;
    }

    private int totalWeeks(ObjectiveType objective, LocalDate raceDate, LocalDate startDate) {
        if (raceDate != null) {
            long days = ChronoUnit.DAYS.between(startDate, raceDate) + 1;
            int weeks = (int) Math.ceil(days / 7.0);
            return Math.max(1, Math.min(52, weeks));
        }
        int weeks = switch (objective) {
            case START_RUNNING, RETURN_TO_RUNNING -> 6;
            case IMPROVE_ENDURANCE, INCREASE_DISTANCE, BREAK_RECORD -> 10;
            case RUN_FASTER, IMPROVE_PACE -> 8;
            default -> 8;
        };
        return weeks;
    }

    private ObjectiveType selectObjective(RunnerPlanInput input) {
        List<ObjectiveType> raceObjectives = input.objectives().stream()
            .filter(objective -> raceDistance(objective) > 0)
            .toList();
        if (!raceObjectives.isEmpty()) {
            return raceObjectives.stream()
                .min(Comparator.comparingInt(objective ->
                    OBJECTIVE_PRIORITY.getOrDefault(objective, 99)))
                .orElseThrow();
        }
        return input.objectives().stream()
            .min(Comparator.comparingInt(objective ->
                OBJECTIVE_PRIORITY.getOrDefault(objective, 99)))
            .orElseThrow(() -> new IllegalArgumentException("Select at least one training objective"));
    }

    private void validate(RunnerPlanInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Runner profile is required");
        }
        if (input.experienceLevel() == null) {
            throw new IllegalArgumentException("Experience level is required to generate a plan");
        }
        if (input.objectives() == null || input.objectives().isEmpty()) {
            throw new IllegalArgumentException("Select at least one training objective");
        }
        if (input.trainingDays() == null || input.trainingDays().isEmpty()) {
            throw new IllegalArgumentException("Select at least one training day");
        }
        for (DayOfWeek day : input.trainingDays()) {
            if (day == null) {
                throw new IllegalArgumentException("Training days must be valid");
            }
        }
    }

    private static double raceDistance(ObjectiveType objective) {
        return switch (objective) {
            case RACE_5K -> 5.0;
            case RACE_10K -> 10.0;
            case RACE_HALF_MARATHON -> 21.1;
            case RACE_MARATHON -> 42.2;
            default -> 0.0;
        };
    }

    private static double distance(DistanceLabel label) {
        return switch (label) {
            case ONE_K -> 1.0;
            case FIVE_K -> 5.0;
            case TEN_K -> 10.0;
            case HALF_MARATHON -> 21.1;
            case MARATHON -> 42.2;
            case OTHER -> 0.0;
        };
    }

    private static int round(double value) {
        return (int) Math.round(value);
    }

    private static String formatKm(double km) {
        return String.format(Locale.ROOT, "%.1f km", km);
    }

    private static String formatRange(int min, int max) {
        return formatPace(min) + "-" + formatPace(max) + "/km";
    }

    private static String formatPace(int seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private record PaceProfile(
        double fiveKSeconds,
        int easyMin,
        int easyMax,
        int recoveryMin,
        int recoveryMax,
        int longMin,
        int longMax,
        int tempoMin,
        int tempoMax,
        int thresholdMin,
        int thresholdMax,
        int intervalMin,
        int intervalMax
    ) {
    }

    private record SessionShape(int easy, int quality, int cross) {
    }
}
