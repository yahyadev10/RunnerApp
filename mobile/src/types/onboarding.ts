export type ExperienceLevel = "BEGINNER" | "INTERMEDIATE" | "ADVANCED";

export type ObjectiveType =
  | "RUN_FASTER"
  | "IMPROVE_ENDURANCE"
  | "INCREASE_DISTANCE"
  | "IMPROVE_PACE"
  | "BREAK_RECORD"
  | "START_RUNNING"
  | "RETURN_TO_RUNNING"
  | "RACE_5K"
  | "RACE_10K"
  | "RACE_HALF_MARATHON"
  | "RACE_MARATHON";

export type RecoveryStatus = "POOR" | "FAIR" | "GOOD";

export type DistanceLabel =
  | "ONE_K"
  | "FIVE_K"
  | "TEN_K"
  | "HALF_MARATHON"
  | "MARATHON"
  | "OTHER";

export type DayOfWeek =
  | "MONDAY"
  | "TUESDAY"
  | "WEDNESDAY"
  | "THURSDAY"
  | "FRIDAY"
  | "SATURDAY"
  | "SUNDAY";

export type PreferredLanguage = "en" | "fr";

export interface PersonalRecord {
  distanceLabel: DistanceLabel;
  timeSeconds: number;
  achievedOn: string | null;
}

export interface OnboardingData {
  fullName: string;
  age: number | null;
  weightKg: number | null;
  heightCm: number | null;
  preferredLanguage: PreferredLanguage;
  timeZone: string;
  experienceLevel: ExperienceLevel | null;
  experienceMonths: number | null;
  weeklyFrequency: number | null;
  avgWeeklyDistanceKm: number | null;
  comfortableDistanceKm: number | null;
  objectives: ObjectiveType[];
  targetRaceDate: string | null;
  targetTimeSeconds: number | null;
  trainingDaysPerWeek: number | null;
  preferredTrainingDays: DayOfWeek[];
  restDays: DayOfWeek[];
  maxSessionMinutes: number | null;
  fatigueLevel: number | null;
  recoveryStatus: RecoveryStatus | null;
  injuries: string | null;
  currentPain: string | null;
  sleepHours: number | null;
  personalRecords: PersonalRecord[];
}

export interface OnboardingStatusResponse {
  completed: boolean;
  completedAt: string | null;
  data?: OnboardingData | null;
}
