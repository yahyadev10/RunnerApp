import { useCallback, useState } from "react";
import { Alert, StyleSheet, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useFocusEffect } from "expo-router";
import { useRouter } from "expo-router";
import {
  Button,
  Card,
  Text,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import {
  ActiveRun,
  clearActiveRun,
  loadActiveRun,
  loadCompletedWorkouts,
  pendingSync,
  StoredCompletedWorkout,
} from "@/features/run/run-storage";
import { syncPendingWorkouts } from "@/services/workout-sync";
import { useAuthStore } from "@/stores/auth-store";
import { radius, spacing } from "@/theme";
import {
  formatClock,
  formatDistance,
  formatDuration,
  formatPace,
  formatShortDate,
} from "@/utils/format";

export default function RunScreen() {
  const theme = useTheme();
  const router = useRouter();
  const user = useAuthStore((state) => state.user);
  const [activeRun, setActiveRun] = useState<ActiveRun | null>(null);
  const [completed, setCompleted] = useState<StoredCompletedWorkout[]>([]);
  const [syncing, setSyncing] = useState(false);
  const [syncMessage, setSyncMessage] = useState<string | null>(null);
  const [now, setNow] = useState(Date.now());

  const refresh = useCallback(async () => {
    if (!user) {
      return;
    }
    const [active, workouts] = await Promise.all([
      loadActiveRun(user.id),
      loadCompletedWorkouts(user.id),
    ]);
    setActiveRun(active);
    setCompleted(workouts);
    if (pendingSync(workouts).length > 0) {
      setSyncing(true);
      const summary = await syncPendingWorkouts(user.id);
      const latest = await loadCompletedWorkouts(user.id);
      setCompleted(latest);
      setSyncMessage(
        summary.pending === 0
          ? "All workouts synced."
          : `${summary.pending} workout${summary.pending === 1 ? "" : "s"} waiting to sync.`,
      );
      setSyncing(false);
    }
  }, [user]);

  useFocusEffect(
    useCallback(() => {
      void refresh();
      const timer = setInterval(() => setNow(Date.now()), 1000);
      return () => clearInterval(timer);
    }, [refresh]),
  );

  const pending = pendingSync(completed);
  const elapsed = activeRun
    ? activeRun.status === "paused" || !activeRun.resumedAt
      ? activeRun.accumulatedSeconds
      : activeRun.accumulatedSeconds +
        Math.max(0, (now - new Date(activeRun.resumedAt).getTime()) / 1000)
    : 0;

  function discardActive() {
    if (!user || !activeRun) {
      return;
    }
    Alert.alert(
      "Discard the active run?",
      "Its recorded GPS data will be deleted.",
      [
        { text: "Cancel", style: "cancel" },
        {
          text: "Discard",
          style: "destructive",
          onPress: () => {
            void clearActiveRun(user.id).then(() => setActiveRun(null));
          },
        },
      ],
    );
  }

  return (
    <Screen>
      <View>
        <Text variant="headlineMedium" style={styles.title}>
          Run
        </Text>
        <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
          GPS tracking, offline storage and post-run feedback.
        </Text>
      </View>

      {activeRun ? (
        <Card mode="contained" style={{ backgroundColor: theme.colors.primaryContainer }}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {activeRun.status === "running" ? "RUN IN PROGRESS" : "RUN PAUSED"}
            </Text>
            <Text variant="displaySmall" style={{ color: theme.colors.onPrimaryContainer }}>
              {formatClock(elapsed)}
            </Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onPrimaryContainer }}>
              {formatDistance(activeRun.distanceKm)} ·{" "}
              {formatPace(
                activeRun.distanceKm > 0.01
                  ? Math.round(elapsed / activeRun.distanceKm)
                  : null,
              )}
            </Text>
            <Button
              mode="contained"
              icon="play"
              onPress={() => router.push("/run/tracking")}
              style={styles.button}
            >
              Resume tracking
            </Button>
            <Button mode="text" textColor={theme.colors.error} onPress={discardActive}>
              Discard run
            </Button>
          </Card.Content>
        </Card>
      ) : (
        <Card mode="contained" style={{ backgroundColor: theme.colors.primaryContainer }}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              READY TO RUN
            </Text>
            <Text variant="headlineSmall" style={{ color: theme.colors.onPrimaryContainer }}>
              Track every kilometre
            </Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onPrimaryContainer }}>
              Live pace, speed, route and distance. Runs stay saved offline until the
              backend confirms them.
            </Text>
            <Button
              mode="contained"
              icon="navigate"
              onPress={() => router.push("/run/tracking")}
              style={styles.button}
              contentStyle={styles.buttonContent}
            >
              Start GPS run
            </Button>
            <Button
              mode="outlined"
              icon="pencil-outline"
              onPress={() => router.push("/run/manual")}
            >
              Log manually
            </Button>
          </Card.Content>
        </Card>
      )}

      {pending.length > 0 ? (
        <Card mode="outlined">
          <Card.Content style={styles.cardContent}>
            <View style={styles.rowBetween}>
              <View style={styles.flex}>
                <Text variant="titleSmall">Offline sync</Text>
                <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  {pending.length} workout{pending.length === 1 ? "" : "s"} waiting for the
                  backend.
                </Text>
              </View>
              <Button
                mode="text"
                loading={syncing}
                disabled={syncing}
                onPress={() => void refresh()}
              >
                Retry
              </Button>
            </View>
            {pending.find((item) => item.lastSyncError)?.lastSyncError ? (
              <Text variant="bodySmall" style={{ color: theme.colors.error }}>
                {pending.find((item) => item.lastSyncError)?.lastSyncError}
              </Text>
            ) : null}
          </Card.Content>
        </Card>
      ) : syncMessage ? (
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          {syncMessage}
        </Text>
      ) : null}

      <View style={styles.sectionHeader}>
        <Text variant="titleMedium">Recent activity</Text>
        <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
          SAVED ON THIS DEVICE
        </Text>
      </View>

      {completed.length === 0 ? (
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              No workouts yet. Start a GPS run or log a session manually.
            </Text>
          </Card.Content>
        </Card>
      ) : (
        completed.slice(0, 8).map((item) => (
          <Card
            key={item.clientWorkoutId}
            mode="elevated"
            onPress={() =>
              router.push({
                pathname: "/run/feedback",
                params: { clientWorkoutId: item.clientWorkoutId },
              })
            }
          >
            <Card.Content style={styles.historyRow}>
              <View
                style={[
                  styles.historyIcon,
                  {
                    backgroundColor: item.syncedAt
                      ? theme.colors.primaryContainer
                      : theme.colors.secondaryContainer,
                  },
                ]}
              >
                <Ionicons
                  name={item.source === "GPS" ? "navigate" : "pencil"}
                  size={18}
                  color={item.syncedAt ? theme.colors.primary : theme.colors.secondary}
                />
              </View>
              <View style={styles.flex}>
                <Text variant="titleSmall">
                  {formatDistance(item.distanceKm)} · {formatDuration(item.durationSeconds)}
                </Text>
                <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  {formatShortDate(item.startedAt.slice(0, 10))} ·{" "}
                  {formatPace(item.avgPaceSecPerKm)}
                  {item.feedback ? ` · RPE ${item.feedback.rpe}` : " · No feedback"}
                </Text>
              </View>
              <View style={styles.syncBadge}>
                <Ionicons
                  name={item.syncedAt ? "cloud-done-outline" : "cloud-offline-outline"}
                  size={18}
                  color={item.syncedAt ? theme.colors.primary : theme.colors.secondary}
                />
                <Text
                  variant="labelSmall"
                  style={{
                    color: item.syncedAt ? theme.colors.primary : theme.colors.secondary,
                  }}
                >
                  {item.syncedAt ? "Synced" : "Pending"}
                </Text>
              </View>
            </Card.Content>
          </Card>
        ))
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  title: {
    fontWeight: "800",
  },
  cardContent: {
    gap: spacing.sm,
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  button: {
    borderRadius: radius.md,
  },
  buttonContent: {
    paddingVertical: spacing.xs,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.md,
  },
  flex: {
    flex: 1,
  },
  sectionHeader: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginTop: spacing.sm,
  },
  historyRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.md,
  },
  historyIcon: {
    width: 42,
    height: 42,
    borderRadius: 14,
    alignItems: "center",
    justifyContent: "center",
  },
  syncBadge: {
    alignItems: "center",
    gap: 2,
  },
});
