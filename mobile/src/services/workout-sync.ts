import {
  loadCompletedWorkouts,
  pendingSync,
  updateCompletedWorkout,
} from "@/features/run/run-storage";
import { tr } from "@/i18n";
import type { CompletedWorkoutPayload } from "@/types/workout";

import { workoutService } from "./workout-service";

export interface SyncSummary {
  synced: number;
  pending: number;
}

export async function syncPendingWorkouts(userId: string): Promise<SyncSummary> {
  const workouts = await loadCompletedWorkouts(userId);
  const pending = pendingSync(workouts);
  let synced = 0;

  for (const stored of pending) {
    try {
      let serverId = stored.serverId;
      if (!serverId) {
        const payload: CompletedWorkoutPayload = {
          clientWorkoutId: stored.clientWorkoutId,
          plannedWorkoutId: stored.plannedWorkoutId,
          startedAt: stored.startedAt,
          finishedAt: stored.finishedAt,
          distanceKm: stored.distanceKm,
          durationSeconds: stored.durationSeconds,
          avgHeartRate: stored.avgHeartRate,
          elevationGainM: stored.elevationGainM,
          source: stored.source,
          routePolyline: stored.routePolyline,
          gpsPoints: stored.gpsPoints,
        };
        const created = stored.plannedWorkoutId
          ? await workoutService.completePlanned(stored.plannedWorkoutId, payload)
          : await workoutService.create(payload);
        serverId = created.id;
        await updateCompletedWorkout(userId, stored.clientWorkoutId, {
          serverId,
          lastSyncError: null,
        });
      }

      let feedbackSyncedAt = stored.feedbackSyncedAt;
      if (stored.feedback && !feedbackSyncedAt) {
        await workoutService.saveFeedback(serverId, stored.feedback);
        feedbackSyncedAt = new Date().toISOString();
      }

      await updateCompletedWorkout(userId, stored.clientWorkoutId, {
        serverId,
        syncedAt: stored.syncedAt ?? new Date().toISOString(),
        feedbackSyncedAt,
        lastSyncError: null,
      });
      synced += 1;
    } catch (error) {
      await updateCompletedWorkout(userId, stored.clientWorkoutId, {
        lastSyncError: tr("We'll sync your run when you're back online."),
      });
    }
  }

  const remaining = pendingSync(await loadCompletedWorkouts(userId)).length;
  return { synced, pending: remaining };
}
