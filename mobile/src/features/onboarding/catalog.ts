import { tr } from "@/i18n";
import type { ComponentProps } from "react";
import type { Ionicons } from "@expo/vector-icons";

import type {
  DayOfWeek,
  DistanceLabel,
  ExperienceLevel,
  ObjectiveType,
  RecoveryStatus,
} from "@/types/onboarding";

type IconName = ComponentProps<typeof Ionicons>["name"];

export interface Option<T extends string> {
  value: T;
  label: string;
  description?: string;
  icon?: IconName;
}

function localizedOption<T extends string>(option: Option<T>): Option<T> {
  const label = option.label;
  const description = option.description;
  return {
    ...option,
    get label() {
      return tr(label);
    },
    get description() {
      return description ? tr(description) : undefined;
    },
  };
}

const objectiveOptions: Option<ObjectiveType>[] = [
  { value: "RUN_FASTER", label: "Run faster", description: "Add structured speed work.", icon: "flash-outline" },
  {
    value: "IMPROVE_ENDURANCE",
    label: "Improve endurance",
    description: "Build a stronger aerobic base.",
    icon: "infinite-outline",
  },
  {
    value: "INCREASE_DISTANCE",
    label: "Increase distance",
    description: "Progressively run farther.",
    icon: "trending-up-outline",
  },
  {
    value: "IMPROVE_PACE",
    label: "Improve average pace",
    description: "Lower your everyday pace.",
    icon: "speedometer-outline",
  },
  {
    value: "BREAK_RECORD",
    label: "Break a personal record",
    description: "Target a new personal best.",
    icon: "trophy-outline",
  },
  {
    value: "START_RUNNING",
    label: "Start running",
    description: "Begin safely from scratch.",
    icon: "walk-outline",
  },
  {
    value: "RETURN_TO_RUNNING",
    label: "Return to running",
    description: "Rebuild after a break.",
    icon: "refresh-outline",
  },
  { value: "RACE_5K", label: "Prepare for a 5K", description: "Race-ready 5K block.", icon: "flag-outline" },
  { value: "RACE_10K", label: "Prepare for a 10K", description: "Race-ready 10K block.", icon: "flag-outline" },
  {
    value: "RACE_HALF_MARATHON",
    label: "Half-marathon",
    description: "21.1 km race preparation.",
    icon: "flag-outline",
  },
  {
    value: "RACE_MARATHON",
    label: "Marathon",
    description: "42.2 km race preparation.",
    icon: "flag-outline",
  },
];

export const OBJECTIVE_OPTIONS = objectiveOptions.map(localizedOption);

export const RACE_OBJECTIVES: ObjectiveType[] = [
  "RACE_5K",
  "RACE_10K",
  "RACE_HALF_MARATHON",
  "RACE_MARATHON",
];

const experienceOptions: Option<ExperienceLevel>[] = [
  {
    value: "BEGINNER",
    label: "Beginner",
    description: "New to running or returning after a long break.",
    icon: "leaf-outline",
  },
  {
    value: "INTERMEDIATE",
    label: "Intermediate",
    description: "Running regularly for a few months.",
    icon: "bicycle-outline",
  },
  {
    value: "ADVANCED",
    label: "Advanced",
    description: "Consistent training with race experience.",
    icon: "rocket-outline",
  },
];

export const EXPERIENCE_OPTIONS = experienceOptions.map(localizedOption);

const recoveryOptions: Option<RecoveryStatus>[] = [
  { value: "POOR", label: "Poor", description: "Tired, sore or poorly recovered.", icon: "battery-dead-outline" },
  { value: "FAIR", label: "Fair", description: "Some fatigue but ready to train.", icon: "battery-half-outline" },
  { value: "GOOD", label: "Good", description: "Rested and feeling strong.", icon: "battery-full-outline" },
];

export const RECOVERY_OPTIONS = recoveryOptions.map(localizedOption);

const dayOptions: Option<DayOfWeek>[] = [
  { value: "MONDAY", label: "Mon" },
  { value: "TUESDAY", label: "Tue" },
  { value: "WEDNESDAY", label: "Wed" },
  { value: "THURSDAY", label: "Thu" },
  { value: "FRIDAY", label: "Fri" },
  { value: "SATURDAY", label: "Sat" },
  { value: "SUNDAY", label: "Sun" },
];

export const DAY_OPTIONS = dayOptions.map(localizedOption);

const distanceOptions: Option<DistanceLabel>[] = [
  { value: "FIVE_K", label: "5K" },
  { value: "TEN_K", label: "10K" },
  { value: "HALF_MARATHON", label: "Half" },
  { value: "MARATHON", label: "Marathon" },
];

export const DISTANCE_OPTIONS = distanceOptions.map(localizedOption);

const distanceLabels: Record<DistanceLabel, string> = {
  ONE_K: "1K",
  FIVE_K: "5K",
  TEN_K: "10K",
  HALF_MARATHON: "Half-marathon",
  MARATHON: "Marathon",
  OTHER: "Other",
};

export const DISTANCE_LABELS = new Proxy(distanceLabels, {
  get(target, key) {
    const value = Reflect.get(target, key);
    return typeof value === "string" ? tr(value) : value;
  },
});
