import type { ComponentProps } from "react";
import type { Ionicons } from "@expo/vector-icons";

import type { PlanStatus, TrainingPhase, WorkoutIntensity, WorkoutType } from "@/types/training";

type IconName = ComponentProps<typeof Ionicons>["name"];

export const WORKOUT_LABELS: Record<WorkoutType, string> = {
  EASY_RUN: "Easy run",
  RECOVERY_RUN: "Recovery run",
  LONG_RUN: "Long run",
  TEMPO_RUN: "Tempo run",
  INTERVAL_TRAINING: "Intervals",
  FARTLEK: "Fartlek",
  THRESHOLD_TRAINING: "Threshold",
  REST_DAY: "Rest day",
  CROSS_TRAINING: "Cross-training",
  RACE: "Race day",
};

export const WORKOUT_ICONS: Record<WorkoutType, IconName> = {
  EASY_RUN: "walk-outline",
  RECOVERY_RUN: "heart-outline",
  LONG_RUN: "trail-sign-outline",
  TEMPO_RUN: "speedometer-outline",
  INTERVAL_TRAINING: "flash-outline",
  FARTLEK: "shuffle-outline",
  THRESHOLD_TRAINING: "pulse-outline",
  REST_DAY: "bed-outline",
  CROSS_TRAINING: "bicycle-outline",
  RACE: "flag-outline",
};

export const PHASE_LABELS: Record<TrainingPhase, string> = {
  BASE_BUILDING: "Base building",
  DEVELOPMENT: "Development",
  SPECIFIC_PREPARATION: "Specific preparation",
  TAPERING: "Tapering",
  RECOVERY: "Recovery",
};

export const INTENSITY_LABELS: Record<WorkoutIntensity, string> = {
  REST: "Rest",
  EASY: "Easy",
  MODERATE: "Moderate",
  HARD: "Hard",
};

export const PLAN_STATUS_LABELS: Record<PlanStatus, string> = {
  ACTIVE: "Active",
  COMPLETED: "Completed",
  ARCHIVED: "Archived",
};

export const DISTANCE_WORKOUT_TYPES: WorkoutType[] = [
  "EASY_RUN",
  "RECOVERY_RUN",
  "LONG_RUN",
  "TEMPO_RUN",
  "INTERVAL_TRAINING",
  "FARTLEK",
  "THRESHOLD_TRAINING",
  "RACE",
];
