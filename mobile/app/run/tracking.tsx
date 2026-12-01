import { tr } from "@/i18n";
import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert,
  AppState,
  Platform,
  StyleSheet,
  View,
} from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import * as Location from "expo-location";
import { useLocalSearchParams, useRouter } from "expo-router";
import {
  ActivityIndicator,
  Button,
  Card,
  IconButton,
  Text,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import {
  startBackgroundLocationUpdates,
  stopBackgroundLocationUpdates,
} from "@/features/run/background-location";
import { createClientId, encodePolyline } from "@/features/run/geo";
import { RouteMap } from "@/features/run/RouteMap";
import {
  ActiveRun,
  addCompletedWorkout,
  clearActiveRun,
  loadActiveRun,
  saveActiveRun,
  setBackgroundRecordingEnabled,
} from "@/features/run/run-storage";
import { applyLocationSample } from "@/features/run/run-tracker";
import { WORKOUT_LABELS } from "@/features/training/catalog";
import { workoutSummary } from "@/features/training/plan-utils";
import { syncPendingWorkouts } from "@/services/workout-sync";
import { trainingService } from "@/services/training-service";
import { useAuthStore } from "@/stores/auth-store";
import { radius, spacing } from "@/theme";
import { formatClock, formatPace, formatSpeed } from "@/utils/format";

export default function RunTrackingScreen() {
  const theme = useTheme();
  const router = useRouter();
  const queryClient = useQueryClient();
  const user = useAuthStore((state) => state.user);
  const params = useLocalSearchParams<{ plannedWorkoutId?: string }>();
  const plannedWorkoutId = params.plannedWorkoutId ?? null;

  const [run, setRun] = useState<ActiveRun | null>(null);
  const [loading, setLoading] = useState(true);
  const [starting, setStarting] = useState(false);
  const [elapsed, setElapsed] = useState(0);
  const [permissionMessage, setPermissionMessage] = useState<string | null>(null);
  const [gpsAccuracy, setGpsAccuracy] = useState<number | null>(null);

  const runRef = useRef<ActiveRun | null>(null);
  const subscriptionRef = useRef<Location.LocationSubscription | null>(null);
  const watchGenerationRef = useRef(0);
  const persistQueueRef = useRef<Promise<void>>(Promise.resolve());

  const plannedQuery = useQuery({
    queryKey: ["workout", plannedWorkoutId],
    queryFn: () => trainingService.workout(plannedWorkoutId as string),
    enabled: Boolean(plannedWorkoutId),
    retry: false,
  });

  const elapsedFor = useCallback((value: ActiveRun) => {
    if (value.status === "paused" || !value.resumedAt) {
      return Math.floor(value.accumulatedSeconds);
    }
    const current = (Date.now() - new Date(value.resumedAt).getTime()) / 1000;
    return Math.floor(value.accumulatedSeconds + Math.max(0, current));
  }, []);

  const persist = useCallback(
    (value: ActiveRun): Promise<void> => {
      if (!user) {
        return Promise.resolve();
      }
      const userId = user.id;
      persistQueueRef.current = persistQueueRef.current
        .then(() => saveActiveRun(userId, value))
        .catch(() => undefined);
      return persistQueueRef.current;
    },
    [user],
  );

  const updateRun = useCallback(
    (next: ActiveRun) => {
      runRef.current = next;
      setRun(next);
      setElapsed(elapsedFor(next));
      persist(next);
    },
    [elapsedFor, persist],
  );

  const stopWatch = useCallback(() => {
    watchGenerationRef.current += 1;
    const subscription = subscriptionRef.current;
    subscriptionRef.current = null;
    try {
      subscription?.remove();
    } catch {
      // Some platform implementations cannot remove a watcher; the generation
      // guard below prevents its callbacks from mutating the run.
    }
  }, []);

  const applyLocation = useCallback(
    (position: Location.LocationObject) => {
      const current = runRef.current;
      if (!current || current.status !== "running") {
        return;
      }
      const coords = position.coords;
      const next = applyLocationSample(current, {
        latitude: coords.latitude,
        longitude: coords.longitude,
        altitudeM: coords.altitude ?? null,
        accuracyM: coords.accuracy ?? null,
        recordedAt: new Date(position.timestamp || Date.now()).toISOString(),
      });
      if (!next) {
        return;
      }
      setGpsAccuracy(coords.accuracy ?? null);
      updateRun(next);
    },
    [updateRun],
  );

  const startWatch = useCallback(async () => {
    stopWatch();
    const generation = watchGenerationRef.current;
    try {
      const subscription = await Location.watchPositionAsync(
        {
          accuracy: Location.Accuracy.High,
          distanceInterval: 5,
          timeInterval: 2000,
        },
        (position) => {
          if (watchGenerationRef.current === generation) {
            applyLocation(position);
          }
        },
      );
      if (watchGenerationRef.current !== generation) {
        try {
          subscription.remove();
        } catch {
          // Ignore watcher implementations that cannot be removed.
        }
        return;
      }
      subscriptionRef.current = subscription;
    } catch {
      setPermissionMessage(
        "GPS updates stopped. Keep this screen open or reopen it to resume tracking.",
      );
    }
  }, [applyLocation, stopWatch]);

  useEffect(() => {
    let active = true;
    async function load() {
      if (!user) {
        return;
      }
      const stored = await loadActiveRun(user.id);
      if (!active) {
        return;
      }
      if (stored) {
        runRef.current = stored;
        setRun(stored);
        setElapsed(elapsedFor(stored));
        if (stored.status === "running") {
          void setBackgroundRecordingEnabled(false);
          void startBackgroundLocationUpdates();
          void startWatch();
        }
      }
      setLoading(false);
    }
    void load();
    return () => {
      active = false;
      stopWatch();
    };
  }, [user?.id, elapsedFor, startWatch, stopWatch, user]);

  useEffect(() => {
    return () => {
      stopWatch();
      const current = runRef.current;
      if (user && current && current.status === "running") {
        void persist(current).then(async () => {
          await setBackgroundRecordingEnabled(true);
          await startBackgroundLocationUpdates();
        });
      }
    };
  }, [persist, stopWatch, user]);

  useEffect(() => {
    if (!run || run.status !== "running") {
      return;
    }
    const timer = setInterval(() => {
      if (runRef.current) {
        setElapsed(elapsedFor(runRef.current));
      }
    }, 1000);
    return () => clearInterval(timer);
  }, [run?.status, elapsedFor]);

  useEffect(() => {
    async function moveToBackground(current: ActiveRun) {
      stopWatch();
      await persist(current);
      if (current.status === "running") {
        await setBackgroundRecordingEnabled(true);
        await startBackgroundLocationUpdates();
      }
    }

    async function returnToForeground(userId: string) {
      await setBackgroundRecordingEnabled(false);
      const stored = await loadActiveRun(userId);
      if (stored) {
        runRef.current = stored;
        setRun(stored);
        setElapsed(elapsedFor(stored));
        if (stored.status === "running") {
          await startBackgroundLocationUpdates();
          await startWatch();
        }
      }
    }

    const subscription = AppState.addEventListener("change", (state) => {
      const current = runRef.current;
      if (!current) {
        return;
      }
      if (state === "active" && user && current.status === "running") {
        void returnToForeground(user.id);
      }
      if (state === "background" || state === "inactive") {
        void moveToBackground(current);
      }
    });
    return () => subscription.remove();
  }, [elapsedFor, persist, startWatch, stopWatch, user]);

  const planned = plannedQuery.data;
  const plannedCompleted = planned?.status === "COMPLETED";

  async function startRun() {
    if (!user) {
      return;
    }
    if (plannedCompleted) {
      Alert.alert(
        "Session already completed",
        "This planned workout is already recorded. Open the run tab to start a free run or log another activity manually.",
      );
      return;
    }
    setStarting(true);
    setPermissionMessage(null);
    try {
      const permission = await Location.requestForegroundPermissionsAsync();
      if (permission.status !== "granted") {
        setPermissionMessage(
          "Location permission is required for GPS tracking. You can still log a manual workout.",
        );
        return;
      }
      if (Platform.OS !== "web") {
        await Location.requestBackgroundPermissionsAsync().catch(() => undefined);
      }
      const now = new Date().toISOString();
      const active: ActiveRun = {
        clientWorkoutId: createClientId(),
        plannedWorkoutId,
        startedAt: now,
        status: "running",
        accumulatedSeconds: 0,
        resumedAt: now,
        distanceKm: 0,
        elevationGainM: 0,
        currentPaceSecPerKm: null,
        points: [],
      };
      updateRun(active);
      await setBackgroundRecordingEnabled(false);
      void startBackgroundLocationUpdates();
      await startWatch();
    } finally {
      setStarting(false);
    }
  }

  function pauseRun() {
    const current = runRef.current;
    if (!current || current.status !== "running") {
      return;
    }
    stopWatch();
    void stopBackgroundLocationUpdates();
    updateRun({
      ...current,
      status: "paused",
      accumulatedSeconds: elapsedFor(current),
      resumedAt: null,
    });
  }

  async function resumeRun() {
    const current = runRef.current;
    if (!current || current.status !== "paused") {
      return;
    }
    updateRun({
      ...current,
      status: "running",
      resumedAt: new Date().toISOString(),
    });
    await setBackgroundRecordingEnabled(false);
    void startBackgroundLocationUpdates();
    await startWatch();
  }

  function confirmDiscard() {
    Alert.alert("Discard this run?", "Recorded GPS data for this run will be deleted.", [
      { text: tr("Cancel"), style: "cancel" },
      {
        text: tr("Discard"),
        style: "destructive",
        onPress: () => {
          if (!user) {
            return;
          }
          stopWatch();
          void stopBackgroundLocationUpdates();
          void clearActiveRun(user.id);
          runRef.current = null;
          setRun(null);
          router.replace("/run");
        },
      },
    ]);
  }

  async function finishRun() {
    const current = runRef.current;
    if (!current || !user) {
      return;
    }
    if (current.distanceKm < 0.01 || current.points.length < 2) {
      Alert.alert("No distance recorded", "Wait for a GPS signal or discard this run.", [
        { text: "Keep running", style: "cancel" },
        { text: tr("Discard"), style: "destructive", onPress: confirmDiscard },
      ]);
      return;
    }
    stopWatch();
    void stopBackgroundLocationUpdates();
    const durationSeconds = Math.max(1, elapsedFor(current));
    const finishedAt = new Date().toISOString();
    const distanceKm = Number(current.distanceKm.toFixed(3));
    const stored = {
      clientWorkoutId: current.clientWorkoutId,
      plannedWorkoutId: current.plannedWorkoutId,
      startedAt: current.startedAt,
      finishedAt,
      distanceKm,
      durationSeconds,
      avgPaceSecPerKm: Math.round(durationSeconds / distanceKm),
      avgHeartRate: null,
      elevationGainM: Number(current.elevationGainM.toFixed(2)),
      source: "GPS" as const,
      routePolyline: encodePolyline(current.points),
      gpsPoints: current.points,
      feedback: null,
      serverId: null,
      syncedAt: null,
      feedbackSyncedAt: null,
      lastSyncError: null,
    };
    await addCompletedWorkout(user.id, stored);
    await clearActiveRun(user.id);
    runRef.current = null;
    setRun(null);
    void syncPendingWorkouts(user.id).then((summary) => {
      if (summary.synced > 0) {
        void queryClient.invalidateQueries({ queryKey: ["training-plan"] });
        void queryClient.invalidateQueries({ queryKey: ["workout"] });
        void queryClient.invalidateQueries({ queryKey: ["performance"] });
      }
    });
    router.replace({
      pathname: "/run/feedback",
      params: { clientWorkoutId: current.clientWorkoutId, justFinished: "1" },
    });
  }

  if (loading) {
    return (
      <Screen>
        <View style={styles.center}>
          <ActivityIndicator size="large" color={theme.colors.primary} />
          <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
            Checking for an active run…
          </Text>
        </View>
      </Screen>
    );
  }

  if (!run) {
    return (
      <Screen>
        <Header
          title="Start a run"
          onBack={() => (router.canGoBack() ? router.back() : router.replace("/run"))}
        />
        <Card mode="contained" style={{ backgroundColor: theme.colors.primaryContainer }}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {planned ? WORKOUT_LABELS[planned.workoutType].toUpperCase() : "FREE RUN"}
            </Text>
            <Text variant="headlineSmall" style={{ color: theme.colors.onPrimaryContainer }}>
              {planned ? WORKOUT_LABELS[planned.workoutType] : "GPS run"}
            </Text>
            {planned ? (
              <Text variant="bodyMedium" style={{ color: theme.colors.onPrimaryContainer }}>
                {workoutSummary(planned)}
              </Text>
            ) : (
              <Text variant="bodyMedium" style={{ color: theme.colors.onPrimaryContainer }}>
                Live distance, pace, speed and route. Your run is saved on this device
                continuously and synced when the network is available.
              </Text>
            )}
            {planned?.coachingExplanation ? (
              <Text
                variant="bodySmall"
                style={{ color: theme.colors.onPrimaryContainer, opacity: 0.85 }}
              >
                {planned.coachingExplanation}
              </Text>
            ) : null}
          </Card.Content>
        </Card>

        {permissionMessage ? (
          <Card mode="outlined">
            <Card.Content style={styles.cardContent}>
              <Text variant="bodyMedium" style={{ color: theme.colors.error }}>
                {permissionMessage}
              </Text>
              <Button mode="text" onPress={() => router.push("/run/manual")}>
                Log manually instead
              </Button>
            </Card.Content>
          </Card>
        ) : null}

        {plannedCompleted ? (
          <Card mode="outlined">
            <Card.Content style={styles.cardContent}>
              <Text variant="titleSmall">This session is already completed</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                It stays in your history. Start a free run or log another activity.
              </Text>
              <Button mode="outlined" onPress={() => router.push("/run/manual")}>
                Log a workout manually
              </Button>
            </Card.Content>
          </Card>
        ) : null}

        <View style={styles.permissionList}>
          <PermissionRow icon="navigate-outline" text="Precise location for pace and route" />
          <PermissionRow icon="battery-half-outline" text="GPS sampling tuned for battery life" />
          <PermissionRow icon="cloud-offline-outline" text="Offline storage, sync when connected" />
        </View>

        <Button
          mode="contained"
          icon="play"
          onPress={() => void startRun()}
          loading={starting}
          disabled={starting || plannedCompleted}
          style={styles.primaryButton}
          contentStyle={styles.primaryButtonContent}
        >
          {tr("Start GPS run")}
        </Button>
        <Button mode="text" onPress={() => router.push("/run/manual")}>
          Log a workout manually
        </Button>
      </Screen>
    );
  }

  const currentPace = run.currentPaceSecPerKm;
  const averagePace =
    run.distanceKm > 0.01 ? Math.round(elapsed / run.distanceKm) : null;
  const accuracyLabel =
    gpsAccuracy === null
      ? "Waiting for GPS"
      : gpsAccuracy <= 12
        ? "GPS strong"
        : gpsAccuracy <= 30
          ? "GPS fair"
          : "GPS weak";
  const accuracyColor =
    gpsAccuracy === null
      ? theme.colors.onSurfaceVariant
      : gpsAccuracy <= 30
        ? theme.colors.primary
        : theme.colors.error;

  return (
    <Screen>
      <Header
        title={run.status === "paused" ? "Run paused" : "Run in progress"}
        onBack={() => {
          Alert.alert(
            "Leave tracking?",
            "Your run stays saved on this device. Reopen the run tab to continue.",
            [
              { text: "Stay", style: "cancel" },
              {
                text: "Leave",
                onPress: () => (router.canGoBack() ? router.back() : router.replace("/run")),
              },
            ],
          );
        }}
      />

      <Card mode="contained" style={[styles.timerCard, { backgroundColor: theme.colors.primaryContainer }]}>
        <Card.Content style={styles.timerContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            {run.status === "running" ? "ELAPSED TIME" : "PAUSED"}
          </Text>
          <Text variant="displayMedium" style={[styles.timer, { color: theme.colors.onPrimaryContainer }]}>
            {formatClock(elapsed)}
          </Text>
          <View style={styles.gpsStatus}>
            <View style={[styles.gpsDot, { backgroundColor: accuracyColor }]} />
            <Text variant="labelSmall" style={{ color: theme.colors.onPrimaryContainer }}>
              {accuracyLabel}
              {gpsAccuracy !== null ? ` · ±${Math.round(gpsAccuracy)} m` : ""}
            </Text>
          </View>
        </Card.Content>
      </Card>

      <Text style={[styles.distance, { color: theme.colors.onBackground }]}>
        {run.distanceKm.toFixed(2)}
        <Text variant="titleMedium" style={{ color: theme.colors.onSurfaceVariant }}>
          {" "}
          km
        </Text>
      </Text>

      <View style={styles.metricsGrid}>
        <LiveMetric label="Current pace" value={formatPace(currentPace)} icon="speedometer-outline" />
        <LiveMetric label="Average pace" value={formatPace(averagePace)} icon="time-outline" />
        <LiveMetric label="Speed" value={formatSpeed(currentPace)} icon="flash-outline" />
        <LiveMetric
          label="Elevation gain"
          value={`${Math.round(run.elevationGainM)} m`}
          icon="trending-up-outline"
        />
      </View>

      <RouteMap points={run.points} height={240} />

      <View style={styles.controls}>
        {run.status === "running" ? (
          <Button
            mode="contained"
            icon="pause"
            onPress={pauseRun}
            style={styles.controlButton}
            contentStyle={styles.primaryButtonContent}
          >
            Pause
          </Button>
        ) : (
          <Button
            mode="contained"
            icon="play"
            onPress={() => void resumeRun()}
            style={styles.controlButton}
            contentStyle={styles.primaryButtonContent}
          >
            Resume
          </Button>
        )}
        <Button
          mode="contained"
          icon="stop"
          onPress={() => void finishRun()}
          style={[styles.controlButton, { backgroundColor: theme.colors.secondary }]}
          contentStyle={styles.primaryButtonContent}
        >
          Finish
        </Button>
      </View>
      <Button mode="text" textColor={theme.colors.error} onPress={confirmDiscard}>
        {tr("Discard run")}
      </Button>
    </Screen>
  );
}

function Header({ title, onBack }: { title: string; onBack: () => void }) {
  return (
    <View style={styles.headerRow}>
      <IconButton icon="arrow-left" onPress={onBack} accessibilityLabel={tr("Go back")} />
      <Text variant="titleMedium" style={styles.headerTitle}>
        {title}
      </Text>
      <View style={styles.headerSpacer} />
    </View>
  );
}

function PermissionRow({
  icon,
  text,
}: {
  icon: keyof typeof Ionicons.glyphMap;
  text: string;
}) {
  const theme = useTheme();
  return (
    <View style={styles.permissionRow}>
      <Ionicons name={icon} size={18} color={theme.colors.primary} />
      <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
        {text}
      </Text>
    </View>
  );
}

function LiveMetric({
  label,
  value,
  icon,
}: {
  label: string;
  value: string;
  icon: keyof typeof Ionicons.glyphMap;
}) {
  const theme = useTheme();
  return (
    <View style={[styles.metric, { backgroundColor: theme.colors.surface }]}>
      <Ionicons name={icon} size={18} color={theme.colors.primary} />
      <Text variant="titleMedium">{value}</Text>
      <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
        {label}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  center: {
    paddingVertical: spacing.xxl,
    alignItems: "center",
    gap: spacing.sm,
  },
  headerRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  headerTitle: {
    fontWeight: "700",
  },
  headerSpacer: {
    width: 48,
  },
  cardContent: {
    gap: spacing.sm,
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  permissionList: {
    gap: spacing.sm,
  },
  permissionRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
  },
  primaryButton: {
    borderRadius: radius.md,
  },
  primaryButtonContent: {
    paddingVertical: spacing.xs,
  },
  timerCard: {
    borderRadius: radius.lg,
  },
  timerContent: {
    alignItems: "center",
    gap: spacing.xs,
  },
  timer: {
    fontVariant: ["tabular-nums"],
    fontWeight: "800",
  },
  gpsStatus: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
  },
  gpsDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  distance: {
    fontSize: 56,
    fontWeight: "800",
    textAlign: "center",
    fontVariant: ["tabular-nums"],
  },
  metricsGrid: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: spacing.sm,
  },
  metric: {
    flexGrow: 1,
    flexBasis: "47%",
    borderRadius: radius.md,
    padding: spacing.md,
    gap: 2,
  },
  controls: {
    flexDirection: "row",
    gap: spacing.sm,
  },
  controlButton: {
    flex: 1,
    borderRadius: radius.md,
  },
});
