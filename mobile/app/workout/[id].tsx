import { StyleSheet, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useQuery } from "@tanstack/react-query";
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
  INTENSITY_LABELS,
  PHASE_LABELS,
  WORKOUT_ICONS,
  WORKOUT_LABELS,
} from "@/features/training/catalog";
import { getErrorMessage } from "@/services/http-error";
import { trainingService } from "@/services/training-service";
import { radius, spacing } from "@/theme";
import type { Workout } from "@/types/training";
import {
  formatDistance,
  formatDuration,
  formatPaceRange,
  formatShortDate,
} from "@/utils/format";

export default function WorkoutDetailScreen() {
  const theme = useTheme();
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();

  const workoutQuery = useQuery({
    queryKey: ["workout", id],
    queryFn: () => trainingService.workout(id),
    enabled: Boolean(id),
    retry: false,
  });

  function goBack() {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/training");
    }
  }

  if (workoutQuery.isPending) {
    return (
      <Screen>
        <Header onBack={goBack} />
        <View style={styles.loading}>
          <ActivityIndicator size="large" color={theme.colors.primary} />
        </View>
      </Screen>
    );
  }

  if (!workoutQuery.data) {
    return (
      <Screen>
        <Header onBack={goBack} />
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="titleMedium">Workout unavailable</Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              {getErrorMessage(workoutQuery.error, "This workout could not be loaded.")}
            </Text>
            <Button mode="contained" onPress={() => void workoutQuery.refetch()}>
              Retry
            </Button>
          </Card.Content>
        </Card>
      </Screen>
    );
  }

  const workout = workoutQuery.data;
  const isRest = workout.workoutType === "REST_DAY";
  const isCompleted = workout.status === "COMPLETED";

  return (
    <Screen>
      <Header onBack={goBack} />

      <Card
        mode="contained"
        style={[styles.hero, { backgroundColor: theme.colors.primaryContainer }]}
      >
        <Card.Content style={styles.heroContent}>
          <View style={styles.heroTop}>
            <View style={[styles.heroIcon, { backgroundColor: theme.colors.surface }]}>
              <Ionicons
                name={WORKOUT_ICONS[workout.workoutType]}
                size={26}
                color={theme.colors.primary}
              />
            </View>
            <View style={[styles.badge, { backgroundColor: theme.colors.surface }]}>
              <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {PHASE_LABELS[workout.phase]}
              </Text>
            </View>
          </View>
          <Text variant="headlineSmall" style={{ color: theme.colors.onPrimaryContainer }}>
            {WORKOUT_LABELS[workout.workoutType]}
          </Text>
          <Text
            variant="bodyMedium"
            style={{ color: theme.colors.onPrimaryContainer, opacity: 0.8 }}
          >
            {formatShortDate(workout.scheduledDate)} · Week {workout.weekNumber}
          </Text>
          <Text variant="bodyMedium" style={{ color: theme.colors.onPrimaryContainer }}>
            {workout.purpose ?? "A planned session in your current training block."}
          </Text>
        </Card.Content>
      </Card>

      {isRest ? null : (
        <>
          <View style={styles.metricsGrid}>
            <Metric
              icon="navigate-outline"
              label="Distance"
              value={formatDistance(workout.plannedDistanceKm)}
            />
            <Metric
              icon="time-outline"
              label="Duration"
              value={formatDuration(workout.estimatedDurationSeconds)}
            />
            <Metric
              icon="speedometer-outline"
              label="Target pace"
              value={formatPaceRange(
                workout.targetPaceMinSecPerKm,
                workout.targetPaceMaxSecPerKm,
              )}
            />
            <Metric
              icon="flame-outline"
              label="Intensity"
              value={INTENSITY_LABELS[workout.intensity]}
            />
          </View>
          <InstructionSection
            title="Warm-up"
            icon="walk-outline"
            text={workout.warmupInstructions}
          />
          <InstructionSection
            title="Main workout"
            icon="flash-outline"
            text={workout.mainInstructions}
            highlight
          />
          <InstructionSection
            title="Recovery intervals"
            icon="refresh-outline"
            text={workout.recoveryIntervals}
          />
          <InstructionSection
            title="Cool-down"
            icon="leaf-outline"
            text={workout.cooldownInstructions}
          />
          <InstructionSection
            title="Why this session"
            icon="bulb-outline"
            text={workout.coachingExplanation}
          />
        </>
      )}

      {isRest ? (
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="titleSmall">Recovery guidance</Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              {workout.mainInstructions ??
                "Full rest or light mobility. Recovery is where adaptation happens."}
            </Text>
          </Card.Content>
        </Card>
      ) : null}

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <View style={styles.rowBetween}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              SESSION STATUS
            </Text>
            <Text variant="labelMedium" style={{ color: theme.colors.primary }}>
              {workout.status}
            </Text>
          </View>
          {isRest ? (
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              Rest days are protected. No completion is required.
            </Text>
          ) : isCompleted ? (
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              This planned session is completed. Open Run to review your saved activity or add
              feedback.
            </Text>
          ) : (
            <>
              <Button
                mode="contained"
                icon="navigate"
                style={styles.actionButton}
                onPress={() =>
                  router.push({
                    pathname: "/run/tracking",
                    params: { plannedWorkoutId: workout.id },
                  })
                }
              >
                Start GPS workout
              </Button>
              <Button
                mode="outlined"
                icon="pencil-outline"
                onPress={() =>
                  router.push({
                    pathname: "/run/manual",
                    params: { plannedWorkoutId: workout.id },
                  })
                }
              >
                Log manually
              </Button>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                GPS runs track distance, pace and route. Both modes complete this planned
                session and ask for recovery feedback.
              </Text>
            </>
          )}
        </Card.Content>
      </Card>
    </Screen>
  );
}

function Header({ onBack }: { onBack: () => void }) {
  return (
    <View style={styles.headerRow}>
      <IconButton icon="arrow-left" onPress={onBack} accessibilityLabel="Go back" />
      <Text variant="titleMedium" style={styles.headerTitle}>
        Workout details
      </Text>
      <View style={styles.headerSpacer} />
    </View>
  );
}

function Metric({
  icon,
  label,
  value,
}: {
  icon: keyof typeof Ionicons.glyphMap;
  label: string;
  value: string;
}) {
  const theme = useTheme();
  return (
    <View style={[styles.metric, { backgroundColor: theme.colors.surface }]}>
      <Ionicons name={icon} size={18} color={theme.colors.primary} />
      <Text variant="titleSmall">{value}</Text>
      <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
        {label}
      </Text>
    </View>
  );
}

function InstructionSection({
  title,
  icon,
  text,
  highlight,
}: {
  title: string;
  icon: keyof typeof Ionicons.glyphMap;
  text: string | null;
  highlight?: boolean;
}) {
  const theme = useTheme();
  if (!text) {
    return null;
  }
  return (
    <Card
      mode="elevated"
      style={
        highlight
          ? { backgroundColor: theme.colors.surfaceVariant, borderRadius: radius.md }
          : undefined
      }
    >
      <Card.Content style={styles.cardContent}>
        <View style={styles.sectionHeader}>
          <Ionicons name={icon} size={18} color={theme.colors.primary} />
          <Text variant="titleSmall">{title}</Text>
        </View>
        <Text variant="bodyMedium" style={styles.instructions}>
          {text}
        </Text>
      </Card.Content>
    </Card>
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
  loading: {
    paddingVertical: spacing.xxl,
    alignItems: "center",
  },
  hero: {
    borderRadius: radius.lg,
  },
  heroContent: {
    gap: spacing.xs,
  },
  heroTop: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginBottom: spacing.xs,
  },
  heroIcon: {
    width: 52,
    height: 52,
    borderRadius: 18,
    alignItems: "center",
    justifyContent: "center",
  },
  badge: {
    paddingVertical: 4,
    paddingHorizontal: spacing.sm,
    borderRadius: radius.pill,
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
  cardContent: {
    gap: spacing.sm,
  },
  sectionHeader: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
  },
  instructions: {
    lineHeight: 21,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  actionButton: {
    marginTop: spacing.xs,
    borderRadius: radius.md,
  },
});
