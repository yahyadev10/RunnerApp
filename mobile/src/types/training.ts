import type { DayOfWeek, ObjectiveType } from "@/types/onboarding";

export type PlanStatus = "ACTIVE" | "COMPLETED" | "ARCHIVED";

export type TrainingPhase =
  | "BASE_BUILDING"
  | "DEVELOPMENT"
  | "SPECIFIC_PREPARATION"
  | "TAPERING"
  | "RECOVERY";

export type WorkoutType =
  | "EASY_RUN"
  | "RECOVERY_RUN"
  | "LONG_RUN"
  | "TEMPO_RUN"
  | "INTERVAL_TRAINING"
  | "FARTLEK"
  | "THRESHOLD_TRAINING"
  | "REST_DAY"
  | "CROSS_TRAINING"
  | "RACE";

export type WorkoutIntensity = "REST" | "EASY" | "MODERATE" | "HARD";

export type WorkoutStatus = "PLANNED" | "IN_PROGRESS" | "COMPLETED" | "MISSED" | "SKIPPED";

export interface Workout {
  id: string;
  planId: string;
  weekNumber: number;
  phase: TrainingPhase;
  scheduledDate: string;
  dayOfWeek: DayOfWeek;
  workoutType: WorkoutType;
  plannedDistanceKm: number | null;
  estimatedDurationSeconds: number | null;
  targetPaceMinSecPerKm: number | null;
  targetPaceMaxSecPerKm: number | null;
  intensity: WorkoutIntensity;
  warmupInstructions: string | null;
  mainInstructions: string | null;
  recoveryIntervals: string | null;
  cooldownInstructions: string | null;
  purpose: string | null;
  coachingExplanation: string | null;
  status: WorkoutStatus;
}

export interface TrainingWeek {
  id: string;
  weekNumber: number;
  startDate: string;
  endDate: string;
  phase: TrainingPhase;
  targetDistanceKm: number;
  targetSessions: number;
  workouts: Workout[];
}

export interface TrainingPlan {
  id: string;
  objectiveType: ObjectiveType;
  startDate: string;
  endDate: string;
  totalWeeks: number;
  weeklyMileageTargetKm: number;
  status: PlanStatus;
  createdAt: string;
  weeks: TrainingWeek[];
}
