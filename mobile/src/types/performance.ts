export type PerformanceRange = "7D" | "30D" | "3M" | "6M" | "ALL";

export type InsightTone = "POSITIVE" | "INFO" | "WARNING";

export type TrendGranularity = "DAY" | "WEEK" | "MONTH";

export type DistanceLabel =
  | "ONE_K"
  | "FIVE_K"
  | "TEN_K"
  | "HALF_MARATHON"
  | "MARATHON"
  | "OTHER";

export interface PreviousPeriod {
  runCount: number;
  distanceKm: number;
}

export interface WorkoutComparison {
  completedWorkoutId: string;
  plannedWorkoutId: string;
  date: string;
  workoutType: string;
  plannedDistanceKm: number | null;
  actualDistanceKm: number;
  plannedPaceSecPerKm: number | null;
  actualPaceSecPerKm: number | null;
  paceDeltaSecPerKm: number | null;
  distanceDeltaKm: number | null;
  rpe: number | null;
}

export interface PersonalRecord {
  id: string;
  distanceLabel: DistanceLabel;
  targetDistanceKm: number;
  actualDistanceKm: number | null;
  timeSeconds: number;
  achievedOn: string | null;
  completedWorkoutId: string | null;
}

export interface PerformanceInsight {
  code: string;
  tone: InsightTone;
  title: string;
  message: string;
}

export interface PerformanceSummary {
  range: PerformanceRange;
  from: string;
  to: string;
  runCount: number;
  totalDistanceKm: number;
  totalDurationSeconds: number;
  avgPaceSecPerKm: number | null;
  longestRunKm: number;
  currentWeekDistanceKm: number;
  currentMonthDistanceKm: number;
  plannedSessions: number;
  completedPlannedSessions: number;
  plannedDistanceKm: number;
  distanceCompletionPct: number | null;
  consistencyPct: number | null;
  avgRpe: number | null;
  avgTiredness: number | null;
  avgRecovery: number | null;
  painReports: number;
  previousPeriod: PreviousPeriod;
  recentComparisons: WorkoutComparison[];
  personalRecords: PersonalRecord[];
  insights: PerformanceInsight[];
}

export interface TrendPoint {
  periodStart: string;
  periodEnd: string;
  runCount: number;
  distanceKm: number;
  durationSeconds: number;
  avgPaceSecPerKm: number | null;
  plannedSessions: number;
  completedPlannedSessions: number;
  plannedDistanceKm: number;
}

export interface PerformanceTrends {
  range: PerformanceRange;
  from: string;
  to: string;
  granularity: TrendGranularity;
  points: TrendPoint[];
}
