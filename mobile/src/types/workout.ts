export type WorkoutSource = "GPS" | "MANUAL";

export interface GpsPointPayload {
  latitude: number;
  longitude: number;
  elevationM: number | null;
  accuracyM: number | null;
  recordedAt: string;
}

export interface WorkoutFeedbackPayload {
  rpe: number;
  tiredness: number | null;
  recovery: number | null;
  pain: boolean;
  painDetails: string | null;
  comments: string | null;
}

export interface WorkoutFeedback extends WorkoutFeedbackPayload {
  id: string;
  createdAt: string;
  updatedAt: string;
}

export interface CompletedWorkoutPayload {
  clientWorkoutId: string;
  plannedWorkoutId: string | null;
  startedAt: string;
  finishedAt: string;
  distanceKm: number;
  durationSeconds: number;
  avgHeartRate: number | null;
  elevationGainM: number | null;
  source: WorkoutSource;
  routePolyline: string | null;
  gpsPoints: GpsPointPayload[];
}

export interface CompletedWorkout extends Omit<CompletedWorkoutPayload, "gpsPoints"> {
  id: string;
  avgPaceSecPerKm: number | null;
  gpsPointCount: number;
  gpsPoints: GpsPointPayload[];
  feedback: WorkoutFeedback | null;
  createdAt: string;
}
