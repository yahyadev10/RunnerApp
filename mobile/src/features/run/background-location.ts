import { Platform } from "react-native";
import * as Location from "expo-location";
import * as TaskManager from "expo-task-manager";

import {
  applyLocationSample,
  LocationSample,
} from "@/features/run/run-tracker";
import {
  getActiveRunUser,
  isBackgroundRecordingEnabled,
  loadActiveRun,
  saveActiveRun,
  setBackgroundRecordingEnabled,
} from "@/features/run/run-storage";

export const BACKGROUND_LOCATION_TASK = "pacepilot-background-location";

interface BackgroundLocationData {
  locations?: Location.LocationObject[];
}

if (
  Platform.OS !== "web" &&
  typeof TaskManager.isTaskDefined === "function" &&
  !TaskManager.isTaskDefined(BACKGROUND_LOCATION_TASK)
) {
  TaskManager.defineTask<BackgroundLocationData>(
    BACKGROUND_LOCATION_TASK,
    async ({ data, error }) => {
      if (error || !data?.locations?.length) {
        return;
      }
      if (!(await isBackgroundRecordingEnabled())) {
        return;
      }
      const userId = await getActiveRunUser();
      if (!userId) {
        return;
      }
      let run = await loadActiveRun(userId);
      if (!run || run.status !== "running") {
        return;
      }
      for (const location of data.locations) {
        const sample: LocationSample = {
          latitude: location.coords.latitude,
          longitude: location.coords.longitude,
          altitudeM: location.coords.altitude ?? null,
          accuracyM: location.coords.accuracy ?? null,
          recordedAt: new Date(location.timestamp || Date.now()).toISOString(),
        };
        run = applyLocationSample(run, sample) ?? run;
      }
      await saveActiveRun(userId, run);
    },
  );
}

export async function startBackgroundLocationUpdates(): Promise<boolean> {
  if (Platform.OS === "web") {
    return false;
  }
  try {
    const available = await TaskManager.isAvailableAsync();
    if (!available) {
      return false;
    }
    const registered = await TaskManager.isTaskRegisteredAsync(
      BACKGROUND_LOCATION_TASK,
    );
    if (!registered) {
      await Location.startLocationUpdatesAsync(BACKGROUND_LOCATION_TASK, {
        accuracy: Location.Accuracy.High,
        distanceInterval: 5,
        timeInterval: 3000,
        pausesUpdatesAutomatically: false,
        showsBackgroundLocationIndicator: true,
        foregroundService: {
          notificationTitle: "PacePilot run in progress",
          notificationBody: "Recording your route, distance and pace.",
          notificationColor: "#0E9F6E",
          killServiceOnDestroy: false,
        },
      });
    }
    return true;
  } catch {
    return false;
  }
}

export async function stopBackgroundLocationUpdates(): Promise<void> {
  await setBackgroundRecordingEnabled(false);
  if (Platform.OS === "web") {
    return;
  }
  try {
    if (
      (await TaskManager.isAvailableAsync()) &&
      (await TaskManager.isTaskRegisteredAsync(BACKGROUND_LOCATION_TASK))
    ) {
      await Location.stopLocationUpdatesAsync(BACKGROUND_LOCATION_TASK);
    }
  } catch {
    return;
  }
}
