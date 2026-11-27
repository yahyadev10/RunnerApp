import { Platform } from "react-native";
import * as Notifications from "expo-notifications";

import { WORKOUT_LABELS } from "@/features/training/catalog";
import type { TrainingPlan, Workout } from "@/types/training";
import { formatDistance, parseIsoDate, todayIsoDate } from "@/utils/format";

const CHANNEL_ID = "workout-reminders";
const REMINDER_HOUR = 8;
const LOOKAHEAD_DAYS = 14;

Notifications.setNotificationHandler({
  handleNotification: async () => ({
    shouldShowAlert: true,
    shouldPlaySound: false,
    shouldSetBadge: false,
  }),
});

export const notificationService = {
  supported: Platform.OS !== "web",

  async ensurePermission(): Promise<boolean> {
    if (!this.supported) {
      return false;
    }
    const current = await Notifications.getPermissionsAsync();
    if (current.granted) {
      await ensureChannel();
      return true;
    }
    const requested = await Notifications.requestPermissionsAsync();
    if (requested.granted) {
      await ensureChannel();
    }
    return requested.granted;
  },

  async schedulePlanReminders(plan: TrainingPlan): Promise<number> {
    if (!this.supported) {
      return 0;
    }
    const granted = await this.ensurePermission();
    if (!granted) {
      return 0;
    }

    await Notifications.cancelAllScheduledNotificationsAsync();
    const now = new Date();
    const workouts = upcomingWorkouts(plan)
      .filter((workout) => {
        const date = reminderDate(workout);
        return date !== null && date > now;
      })
      .slice(0, 8);

    for (const workout of workouts) {
      const date = reminderDate(workout);
      if (!date) {
        continue;
      }
      await Notifications.scheduleNotificationAsync({
        identifier: `workout-${workout.id}`,
        content: {
          title: `Today: ${WORKOUT_LABELS[workout.workoutType]}`,
          body: workout.plannedDistanceKm
            ? `${formatDistance(workout.plannedDistanceKm)} planned. Open PacePilot for the full session.`
            : workout.mainInstructions ?? "Open PacePilot for today's session.",
          data: { workoutId: workout.id },
        },
        trigger: {
          type: Notifications.SchedulableTriggerInputTypes.DATE,
          date,
          channelId: CHANNEL_ID,
        },
      });
    }
    return workouts.length;
  },

  async cancelPlanReminders(): Promise<void> {
    if (!this.supported) {
      return;
    }
    await Notifications.cancelAllScheduledNotificationsAsync();
  },
};

function upcomingWorkouts(plan: TrainingPlan): Workout[] {
  const today = todayIsoDate();
  const end = new Date();
  end.setDate(end.getDate() + LOOKAHEAD_DAYS);
  const endKey = end.toISOString().slice(0, 10);

  return plan.weeks
    .flatMap((week) => week.workouts)
    .filter(
      (workout) =>
        workout.status === "PLANNED" &&
        workout.workoutType !== "REST_DAY" &&
        workout.scheduledDate >= today &&
        workout.scheduledDate <= endKey,
    )
    .sort((left, right) => left.scheduledDate.localeCompare(right.scheduledDate));
}

function reminderDate(workout: Workout): Date | null {
  const date = parseIsoDate(workout.scheduledDate);
  if (!date) {
    return null;
  }
  date.setHours(REMINDER_HOUR, 0, 0, 0);
  return date;
}

async function ensureChannel(): Promise<void> {
  if (Platform.OS !== "android") {
    return;
  }
  await Notifications.setNotificationChannelAsync(CHANNEL_ID, {
    name: "Workout reminders",
    importance: Notifications.AndroidImportance.DEFAULT,
    sound: null,
  });
}
