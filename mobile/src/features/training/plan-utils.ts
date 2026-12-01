import { tr } from "@/i18n";
import type { TrainingPlan, TrainingWeek, Workout } from "@/types/training";
import {
  formatDistance,
  formatDuration,
  formatPaceRange,
  parseIsoDate,
} from "@/utils/format";

export function findCurrentWeek(plan: TrainingPlan, today: string): TrainingWeek | undefined {
  return plan.weeks.find((week) => week.startDate <= today && week.endDate >= today);
}

export function findRelevantWeek(plan: TrainingPlan, today: string): TrainingWeek | undefined {
  return (
    findCurrentWeek(plan, today) ??
    plan.weeks.find((week) => week.startDate > today) ??
    plan.weeks[plan.weeks.length - 1]
  );
}

export function weekContainsToday(week: TrainingWeek, today: string): boolean {
  return week.startDate <= today && week.endDate >= today;
}

export function findNextSession(plan: TrainingPlan | undefined, today: string): Workout | undefined {
  if (!plan) {
    return undefined;
  }
  return plan.weeks
    .flatMap((week) => week.workouts)
    .filter((workout) => workout.workoutType !== "REST_DAY" && workout.scheduledDate >= today)
    .sort((a, b) => a.scheduledDate.localeCompare(b.scheduledDate))[0];
}

export function findTodayWorkout(plan: TrainingPlan | undefined, today: string): Workout | undefined {
  if (!plan) {
    return undefined;
  }
  return plan.weeks
    .flatMap((week) => week.workouts)
    .find((workout) => workout.scheduledDate === today);
}

export function calculatePlanProgress(plan: TrainingPlan, today: string): number {
  const start = parseIsoDate(plan.startDate)?.getTime();
  const end = parseIsoDate(plan.endDate)?.getTime();
  const now = parseIsoDate(today)?.getTime();
  if (start === undefined || end === undefined || now === undefined || end <= start) {
    return 0;
  }
  return Math.max(0, Math.min(100, Math.round(((now - start) / (end - start)) * 100)));
}

export function workoutSummary(workout: Workout): string {
  if (workout.workoutType === "REST_DAY") {
    return tr("Recovery and adaptation");
  }
  const parts: string[] = [];
  if (workout.plannedDistanceKm !== null) {
    parts.push(formatDistance(workout.plannedDistanceKm));
  }
  if (workout.targetPaceMinSecPerKm !== null && workout.targetPaceMaxSecPerKm !== null) {
    parts.push(formatPaceRange(workout.targetPaceMinSecPerKm, workout.targetPaceMaxSecPerKm));
  }
  if (workout.estimatedDurationSeconds !== null) {
    parts.push(formatDuration(workout.estimatedDurationSeconds));
  }
  return parts.join(" · ") || tr("Open for instructions");
}
