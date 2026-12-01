import { tr } from "@/i18n";
import { useEffect, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useLocalSearchParams, useRouter } from "expo-router";
import { StyleSheet, View } from "react-native";
import {
  ActivityIndicator,
  Button,
  Card,
  IconButton,
  Switch,
  Text,
  TextInput,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import { RouteMap } from "@/features/run/RouteMap";
import {
  findCompletedWorkout,
  StoredCompletedWorkout,
  updateCompletedWorkout,
} from "@/features/run/run-storage";
import { syncPendingWorkouts } from "@/services/workout-sync";
import { useAuthStore } from "@/stores/auth-store";
import { radius, spacing } from "@/theme";
import { formatDistance, formatDuration, formatPace, formatShortDate } from "@/utils/format";

const RPE_HINTS: Record<number, string> = {
  1: "Very easy",
  2: tr("Easy"),
  3: "Comfortable",
  4: tr("Moderate"),
  5: "Some effort",
  6: "Working",
  7: tr("Hard"),
  8: "Very hard",
  9: "Near maximal",
  10: "Maximal",
};

export default function RunFeedbackScreen() {
  const theme = useTheme();
  const router = useRouter();
  const queryClient = useQueryClient();
  const user = useAuthStore((state) => state.user);
  const params = useLocalSearchParams<{ clientWorkoutId?: string; justFinished?: string }>();
  const clientWorkoutId = params.clientWorkoutId;

  const [workout, setWorkout] = useState<StoredCompletedWorkout | null>(null);
  const [loading, setLoading] = useState(true);
  const [rpe, setRpe] = useState<number | null>(null);
  const [tiredness, setTiredness] = useState<number | null>(null);
  const [recovery, setRecovery] = useState<number | null>(null);
  const [pain, setPain] = useState(false);
  const [painDetails, setPainDetails] = useState("");
  const [comments, setComments] = useState("");
  const [saving, setSaving] = useState(false);
  const [resultMessage, setResultMessage] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    async function load() {
      if (!user || !clientWorkoutId) {
        setLoading(false);
        return;
      }
      const stored = await findCompletedWorkout(user.id, clientWorkoutId);
      if (!active) {
        return;
      }
      setWorkout(stored);
      if (stored?.feedback) {
        setRpe(stored.feedback.rpe);
        setTiredness(stored.feedback.tiredness);
        setRecovery(stored.feedback.recovery);
        setPain(stored.feedback.pain);
        setPainDetails(stored.feedback.painDetails ?? "");
        setComments(stored.feedback.comments ?? "");
      }
      setLoading(false);

      if (stored && !stored.syncedAt) {
        const summary = await syncPendingWorkouts(user.id);
        const refreshed = await findCompletedWorkout(user.id, clientWorkoutId);
        if (active) {
          setWorkout(refreshed);
          if (summary.synced > 0) {
            void queryClient.invalidateQueries({ queryKey: ["training-plan"] });
            void queryClient.invalidateQueries({ queryKey: ["workout"] });
            void queryClient.invalidateQueries({ queryKey: ["performance"] });
            void queryClient.invalidateQueries({ queryKey: ["adaptation"] });
          }
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [clientWorkoutId, queryClient, user]);

  async function save(skip = false) {
    if (!user || !workout) {
      return;
    }
    if (!skip && rpe === null) {
      setResultMessage("Select how difficult the workout felt.");
      return;
    }
    setSaving(true);
    setResultMessage(null);
    try {
      if (!skip) {
        await updateCompletedWorkout(user.id, workout.clientWorkoutId, {
          feedback: {
            rpe: rpe as number,
            tiredness,
            recovery,
            pain,
            painDetails: pain ? painDetails.trim() || null : null,
            comments: comments.trim() || null,
          },
          feedbackSyncedAt: null,
        });
      }
      const summary = await syncPendingWorkouts(user.id);
      if (summary.synced > 0) {
        void queryClient.invalidateQueries({ queryKey: ["training-plan"] });
        void queryClient.invalidateQueries({ queryKey: ["workout"] });
        void queryClient.invalidateQueries({ queryKey: ["performance"] });
        void queryClient.invalidateQueries({ queryKey: ["adaptation"] });
      }
      if (summary.pending > 0) {
        setResultMessage(tr("Saved on this device. We'll sync it when you're back online."));
        return;
      }
      router.replace("/run");
    } finally {
      setSaving(false);
    }
  }

  if (loading) {
    return (
      <Screen>
        <View style={styles.center}>
          <ActivityIndicator size="large" color={theme.colors.primary} />
        </View>
      </Screen>
    );
  }

  if (!workout) {
    return (
      <Screen>
        <Header onBack={() => router.replace("/run")} />
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="titleMedium">Workout not found</Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              It may have been removed from this device.
            </Text>
            <Button mode="contained" onPress={() => router.replace("/run")}>
              Back to run
            </Button>
          </Card.Content>
        </Card>
      </Screen>
    );
  }

  return (
    <Screen>
      <Header onBack={() => router.replace("/run")} />

      <Card mode="contained" style={{ backgroundColor: theme.colors.primaryContainer }}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            {params.justFinished === "1" ? "RUN SAVED" : "WORKOUT FEEDBACK"}
          </Text>
          <Text variant="headlineSmall" style={{ color: theme.colors.onPrimaryContainer }}>
            {params.justFinished === "1" ? "Nice work." : "How did it go?"}
          </Text>
          <Text variant="bodyMedium" style={{ color: theme.colors.onPrimaryContainer }}>
            {formatShortDate(workout.startedAt.slice(0, 10))} ·{" "}
            {formatDistance(workout.distanceKm)} · {formatDuration(workout.durationSeconds)} ·{" "}
            {formatPace(workout.avgPaceSecPerKm)}
          </Text>
          {!workout.syncedAt ? (
            <Text
              variant="bodySmall"
              style={{ color: theme.colors.onPrimaryContainer, opacity: 0.85 }}
            >
              Stored offline. Sync will retry automatically.
            </Text>
          ) : null}
        </Card.Content>
      </Card>

      {workout.source === "GPS" ? <RouteMap points={workout.gpsPoints} height={150} /> : null}

      <Scale
        title="How difficult was the workout?"
        subtitle="RPE 1 = very easy · 10 = maximal"
        value={rpe}
        onChange={setRpe}
        hint={rpe !== null ? RPE_HINTS[rpe] : undefined}
      />

      <Scale
        title="How tired do you feel?"
        subtitle="1 = fresh · 10 = exhausted"
        value={tiredness}
        onChange={setTiredness}
      />

      <Scale
        title="How is your recovery?"
        subtitle="1 = poor · 10 = fully recovered"
        value={recovery}
        onChange={setRecovery}
      />

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <View style={styles.rowBetween}>
            <View style={styles.flex}>
              <Text variant="titleSmall">Did you experience pain?</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                This is stored for your training history and is not a diagnosis.
              </Text>
            </View>
            <Switch value={pain} onValueChange={setPain} />
          </View>
          {pain ? (
            <TextInput
              mode="outlined"
              label="Where and how did it feel?"
              value={painDetails}
              onChangeText={setPainDetails}
              multiline
            />
          ) : null}
        </Card.Content>
      </Card>

      <TextInput
        mode="outlined"
        label="Additional comments (optional)"
        value={comments}
        onChangeText={setComments}
        multiline
        numberOfLines={4}
      />

      {resultMessage ? (
        <Text variant="bodySmall" style={{ color: theme.colors.error }}>
          {resultMessage}
        </Text>
      ) : null}

      <Button
        mode="contained"
        icon="check"
        onPress={() => void save(false)}
        loading={saving}
        disabled={saving || rpe === null}
        style={styles.actionButton}
        contentStyle={styles.actionContent}
      >
        Save feedback
      </Button>
      <Button mode="text" onPress={() => void save(true)} disabled={saving}>
        Skip for now
      </Button>
    </Screen>
  );
}

function Header({ onBack }: { onBack: () => void }) {
  return (
    <View style={styles.headerRow}>
      <IconButton icon="arrow-left" onPress={onBack} accessibilityLabel={tr("Go back")} />
      <Text variant="titleMedium" style={styles.headerTitle}>
        Post-run feedback
      </Text>
      <View style={styles.headerSpacer} />
    </View>
  );
}

function Scale({
  title,
  subtitle,
  value,
  onChange,
  hint,
}: {
  title: string;
  subtitle: string;
  value: number | null;
  onChange: (value: number) => void;
  hint?: string;
}) {
  const theme = useTheme();
  return (
    <Card mode="elevated">
      <Card.Content style={styles.cardContent}>
        <View>
          <Text variant="titleSmall">{title}</Text>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {subtitle}
          </Text>
        </View>
        <View style={styles.scaleRow}>
          {Array.from({ length: 10 }, (_, index) => index + 1).map((score) => {
            const selected = value === score;
            return (
              <Button
                key={score}
                mode={selected ? "contained" : "outlined"}
                compact
                onPress={() => onChange(score)}
                style={styles.scaleButton}
                contentStyle={styles.scaleButtonContent}
                accessibilityLabel={`${title} ${score}`}
              >
                {score}
              </Button>
            );
          })}
        </View>
        {hint ? (
          <Text variant="labelMedium" style={{ color: theme.colors.primary }}>
            {hint}
          </Text>
        ) : null}
      </Card.Content>
    </Card>
  );
}

const styles = StyleSheet.create({
  center: {
    paddingVertical: spacing.xxl,
    alignItems: "center",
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
  scaleRow: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: 6,
  },
  scaleButton: {
    borderRadius: radius.sm,
    minWidth: 0,
  },
  scaleButtonContent: {
    paddingHorizontal: 0,
    minWidth: 30,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.md,
  },
  flex: {
    flex: 1,
  },
  actionButton: {
    borderRadius: radius.md,
  },
  actionContent: {
    paddingVertical: spacing.xs,
  },
});
