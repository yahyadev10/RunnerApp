import AsyncStorage from "@react-native-async-storage/async-storage";

import type {
  GpsPointPayload,
  WorkoutFeedbackPayload,
  WorkoutSource,
} from "@/types/workout";

export interface ActiveRun {
  clientWorkoutId: string;
  plannedWorkoutId: string | null;
  startedAt: string;
  status: "running" | "paused";
  accumulatedSeconds: number;
  resumedAt: string | null;
  distanceKm: number;
  elevationGainM: number;
  currentPaceSecPerKm: number | null;
  points: GpsPointPayload[];
}

export interface StoredCompletedWorkout {
  clientWorkoutId: string;
  plannedWorkoutId: string | null;
  startedAt: string;
  finishedAt: string;
  distanceKm: number;
  durationSeconds: number;
  avgPaceSecPerKm: number | null;
  avgHeartRate: number | null;
  elevationGainM: number | null;
  source: WorkoutSource;
  routePolyline: string | null;
  gpsPoints: GpsPointPayload[];
  feedback: WorkoutFeedbackPayload | null;
  serverId: string | null;
  syncedAt: string | null;
  feedbackSyncedAt: string | null;
  lastSyncError: string | null;
}

const MAX_LOCAL_WORKOUTS = 200;
const ACTIVE_RUN_USER_KEY = "pacepilot.run.activeUser.v1";
const BACKGROUND_RECORDING_KEY = "pacepilot.run.backgroundRecording.v1";

function activeKey(userId: string): string {
  return `pacepilot.run.active.${userId}.v1`;
}

function completedKey(userId: string): string {
  return `pacepilot.run.completed.${userId}.v1`;
}

export async function loadActiveRun(userId: string): Promise<ActiveRun | null> {
  try {
    const raw = await AsyncStorage.getItem(activeKey(userId));
    if (!raw) {
      return null;
    }
    return JSON.parse(raw) as ActiveRun;
  } catch {
    return null;
  }
}

export async function saveActiveRun(userId: string, run: ActiveRun): Promise<void> {
  await AsyncStorage.multiSet([
    [activeKey(userId), JSON.stringify(run)],
    [ACTIVE_RUN_USER_KEY, userId],
  ]);
}

export async function clearActiveRun(userId: string): Promise<void> {
  const activeUser = await AsyncStorage.getItem(ACTIVE_RUN_USER_KEY);
  await AsyncStorage.removeItem(activeKey(userId));
  if (activeUser === userId) {
    await AsyncStorage.multiRemove([ACTIVE_RUN_USER_KEY, BACKGROUND_RECORDING_KEY]);
  }
}

export async function getActiveRunUser(): Promise<string | null> {
  return AsyncStorage.getItem(ACTIVE_RUN_USER_KEY);
}

export async function setBackgroundRecordingEnabled(enabled: boolean): Promise<void> {
  if (enabled) {
    await AsyncStorage.setItem(BACKGROUND_RECORDING_KEY, "1");
  } else {
    await AsyncStorage.removeItem(BACKGROUND_RECORDING_KEY);
  }
}

export async function isBackgroundRecordingEnabled(): Promise<boolean> {
  return (await AsyncStorage.getItem(BACKGROUND_RECORDING_KEY)) === "1";
}

export async function loadCompletedWorkouts(
  userId: string,
): Promise<StoredCompletedWorkout[]> {
  try {
    const raw = await AsyncStorage.getItem(completedKey(userId));
    if (!raw) {
      return [];
    }
    const parsed = JSON.parse(raw) as StoredCompletedWorkout[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

async function saveCompletedWorkouts(
  userId: string,
  workouts: StoredCompletedWorkout[],
): Promise<void> {
  const trimmed = [...workouts]
    .sort((a, b) => new Date(b.finishedAt).getTime() - new Date(a.finishedAt).getTime())
    .slice(0, MAX_LOCAL_WORKOUTS);
  await AsyncStorage.setItem(completedKey(userId), JSON.stringify(trimmed));
}

export async function addCompletedWorkout(
  userId: string,
  workout: StoredCompletedWorkout,
): Promise<void> {
  const workouts = await loadCompletedWorkouts(userId);
  const withoutDuplicate = workouts.filter(
    (item) => item.clientWorkoutId !== workout.clientWorkoutId,
  );
  await saveCompletedWorkouts(userId, [workout, ...withoutDuplicate]);
}

export async function updateCompletedWorkout(
  userId: string,
  clientWorkoutId: string,
  patch: Partial<StoredCompletedWorkout>,
): Promise<void> {
  const workouts = await loadCompletedWorkouts(userId);
  const updated = workouts.map((item) =>
    item.clientWorkoutId === clientWorkoutId ? { ...item, ...patch } : item,
  );
  await saveCompletedWorkouts(userId, updated);
}

export async function findCompletedWorkout(
  userId: string,
  clientWorkoutId: string,
): Promise<StoredCompletedWorkout | null> {
  const workouts = await loadCompletedWorkouts(userId);
  return workouts.find((item) => item.clientWorkoutId === clientWorkoutId) ?? null;
}

export function pendingSync(workouts: StoredCompletedWorkout[]): StoredCompletedWorkout[] {
  return workouts.filter(
    (item) => !item.syncedAt || (Boolean(item.feedback) && !item.feedbackSyncedAt),
  );
}
