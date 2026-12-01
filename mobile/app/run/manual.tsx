import { tr } from "@/i18n";
import { useMemo, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useLocalSearchParams, useRouter } from "expo-router";
import { StyleSheet, View } from "react-native";
import {
  Button,
  Card,
  HelperText,
  IconButton,
  Text,
  TextInput,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import { createClientId } from "@/features/run/geo";
import { addCompletedWorkout } from "@/features/run/run-storage";
import { workoutSummary } from "@/features/training/plan-utils";
import { trainingService } from "@/services/training-service";
import { syncPendingWorkouts } from "@/services/workout-sync";
import { useAuthStore } from "@/stores/auth-store";
import { radius, spacing } from "@/theme";

interface FormErrors {
  distance?: string;
  duration?: string;
  heartRate?: string;
}

export default function ManualWorkoutScreen() {
  const theme = useTheme();
  const router = useRouter();
  const queryClient = useQueryClient();
  const user = useAuthStore((state) => state.user);
  const params = useLocalSearchParams<{ plannedWorkoutId?: string }>();
  const plannedWorkoutId = params.plannedWorkoutId ?? null;

  const [distance, setDistance] = useState("");
  const [minutes, setMinutes] = useState("");
  const [seconds, setSeconds] = useState("");
  const [heartRate, setHeartRate] = useState("");
  const [elevation, setElevation] = useState("");
  const [errors, setErrors] = useState<FormErrors>({});
  const [saving, setSaving] = useState(false);

  const plannedQuery = useQuery({
    queryKey: ["workout", plannedWorkoutId],
    queryFn: () => trainingService.workout(plannedWorkoutId as string),
    enabled: Boolean(plannedWorkoutId),
    retry: false,
  });

  const planned = plannedQuery.data;

  const parsed = useMemo(() => {
    const distanceKm = Number(distance.replace(",", "."));
    const minutesValue = Number(minutes || "0");
    const secondsValue = Number(seconds || "0");
    return {
      distanceKm,
      durationSeconds: minutesValue * 60 + secondsValue,
      heartRate: heartRate.trim() ? Number(heartRate) : null,
      elevation: elevation.trim() ? Number(elevation.replace(",", ".")) : null,
    };
  }, [distance, elevation, heartRate, minutes, seconds]);

  function validate(): boolean {
    const next: FormErrors = {};
    if (!Number.isFinite(parsed.distanceKm) || parsed.distanceKm <= 0) {
      next.distance = "Enter a distance greater than 0 km.";
    }
    if (!Number.isFinite(parsed.durationSeconds) || parsed.durationSeconds <= 0) {
      next.duration = "Enter a duration greater than 0.";
    } else if (parsed.durationSeconds > 172800) {
      next.duration = "Duration looks too long.";
    }
    if (
      parsed.heartRate !== null &&
      (!Number.isFinite(parsed.heartRate) ||
        parsed.heartRate < 30 ||
        parsed.heartRate > 250)
    ) {
      next.heartRate = "Heart rate must be between 30 and 250 bpm.";
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  }

  async function save() {
    if (!user || !validate()) {
      return;
    }
    if (planned?.status === "COMPLETED") {
      setErrors({ distance: "This planned session is already completed." });
      return;
    }
    setSaving(true);
    try {
      const finishedAt = new Date();
      const durationSeconds = Math.round(parsed.durationSeconds);
      const startedAt = new Date(finishedAt.getTime() - durationSeconds * 1000);
      const clientWorkoutId = createClientId();
      await addCompletedWorkout(user.id, {
        clientWorkoutId,
        plannedWorkoutId,
        startedAt: startedAt.toISOString(),
        finishedAt: finishedAt.toISOString(),
        distanceKm: Number(parsed.distanceKm.toFixed(3)),
        durationSeconds,
        avgPaceSecPerKm: Math.round(durationSeconds / parsed.distanceKm),
        avgHeartRate: parsed.heartRate,
        elevationGainM:
          parsed.elevation !== null && parsed.elevation >= 0 ? parsed.elevation : null,
        source: "MANUAL",
        routePolyline: null,
        gpsPoints: [],
        feedback: null,
        serverId: null,
        syncedAt: null,
        feedbackSyncedAt: null,
        lastSyncError: null,
      });
      void syncPendingWorkouts(user.id).then((summary) => {
        if (summary.synced > 0) {
          void queryClient.invalidateQueries({ queryKey: ["training-plan"] });
          void queryClient.invalidateQueries({ queryKey: ["workout"] });
          void queryClient.invalidateQueries({ queryKey: ["performance"] });
        }
      });
      router.replace({
        pathname: "/run/feedback",
        params: { clientWorkoutId },
      });
    } finally {
      setSaving(false);
    }
  }

  return (
    <Screen>
      <View style={styles.headerRow}>
        <IconButton
          icon="arrow-left"
          onPress={() => (router.canGoBack() ? router.back() : router.replace("/run"))}
          accessibilityLabel={tr("Go back")}
        />
        <Text variant="titleMedium" style={styles.headerTitle}>
          Log a workout
        </Text>
        <View style={styles.headerSpacer} />
      </View>

      {planned ? (
        <Card mode="contained" style={{ backgroundColor: theme.colors.primaryContainer }}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              LINKED PLANNED SESSION
            </Text>
            <Text variant="titleMedium" style={{ color: theme.colors.onPrimaryContainer }}>
              {workoutSummary(planned)}
            </Text>
          </Card.Content>
        </Card>
      ) : null}

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <Text variant="titleSmall">Distance and time</Text>
          <TextInput
            mode="outlined"
            label="Distance (km)"
            keyboardType="decimal-pad"
            value={distance}
            onChangeText={setDistance}
            error={Boolean(errors.distance)}
          />
          <HelperText type="error" visible={Boolean(errors.distance)}>
            {errors.distance}
          </HelperText>
          <View style={styles.row}>
            <View style={styles.flex}>
              <TextInput
                mode="outlined"
                label="Minutes"
                keyboardType="number-pad"
                value={minutes}
                onChangeText={setMinutes}
              />
            </View>
            <View style={styles.flex}>
              <TextInput
                mode="outlined"
                label="Seconds"
                keyboardType="number-pad"
                value={seconds}
                onChangeText={setSeconds}
              />
            </View>
          </View>
          <HelperText type="error" visible={Boolean(errors.duration)}>
            {errors.duration}
          </HelperText>
        </Card.Content>
      </Card>

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <Text variant="titleSmall">Optional metrics</Text>
          <TextInput
            mode="outlined"
            label="Average heart rate (bpm)"
            keyboardType="number-pad"
            value={heartRate}
            onChangeText={setHeartRate}
            error={Boolean(errors.heartRate)}
          />
          <HelperText type="error" visible={Boolean(errors.heartRate)}>
            {errors.heartRate}
          </HelperText>
          <TextInput
            mode="outlined"
            label="Elevation gain (m)"
            keyboardType="decimal-pad"
            value={elevation}
            onChangeText={setElevation}
          />
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            Only record values you measured. Pace is calculated from distance and time.
          </Text>
        </Card.Content>
      </Card>

      <Button
        mode="contained"
        icon="content-save-outline"
        onPress={() => void save()}
        loading={saving}
        disabled={saving}
        style={styles.saveButton}
        contentStyle={styles.saveButtonContent}
      >
        Save workout
      </Button>
    </Screen>
  );
}

const styles = StyleSheet.create({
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
  row: {
    flexDirection: "row",
    gap: spacing.sm,
  },
  flex: {
    flex: 1,
  },
  saveButton: {
    borderRadius: radius.md,
  },
  saveButtonContent: {
    paddingVertical: spacing.xs,
  },
});
