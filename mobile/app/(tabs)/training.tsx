import { tr } from "@/i18n";
import { useEffect, useMemo, useState } from "react";
import { Alert, StyleSheet, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "expo-router";
import {
  ActivityIndicator,
  Button,
  Card,
  IconButton,
  ProgressBar,
  Text,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import {
  ADAPTATION_DESCRIPTIONS,
  ADAPTATION_ICONS,
  ADAPTATION_LABELS,
} from "@/features/adaptation/catalog";
import { OBJECTIVE_OPTIONS } from "@/features/onboarding/catalog";
import {
  INTENSITY_LABELS,
  PHASE_LABELS,
  WORKOUT_ICONS,
  WORKOUT_LABELS,
} from "@/features/training/catalog";
import {
  calculatePlanProgress,
  findNextSession,
  findRelevantWeek,
  weekContainsToday,
  workoutSummary,
} from "@/features/training/plan-utils";
import { adaptationService } from "@/services/adaptation-service";
import { getErrorMessage, isNotFoundError } from "@/services/http-error";
import { trainingService } from "@/services/training-service";
import { radius, spacing } from "@/theme";
import type { TrainingAdaptation } from "@/types/adaptation";
import type { Workout } from "@/types/training";
import {
  formatDateRange,
  formatDistance,
  formatShortDate,
  parseIsoDate,
  todayIsoDate,
} from "@/utils/format";

export default function TrainingScreen() {
  const theme = useTheme();
  const router = useRouter();
  const queryClient = useQueryClient();
  const [selectedWeek, setSelectedWeek] = useState<number | null>(null);
  const [showAdaptationHistory, setShowAdaptationHistory] = useState(false);
  const today = todayIsoDate();

  const planQuery = useQuery({
    queryKey: ["training-plan", "current"],
    queryFn: trainingService.current,
    retry: false,
  });

  const plan = planQuery.data;
  const noPlan = isNotFoundError(planQuery.error);

  const adaptationQuery = useQuery({
    queryKey: ["adaptation", "history"],
    queryFn: () => adaptationService.history(10),
    enabled: Boolean(plan),
    retry: false,
  });

  const analyzeMutation = useMutation({
    mutationFn: adaptationService.analyze,
    onSuccess: (created) => {
      queryClient.setQueryData<TrainingAdaptation[]>(
        ["adaptation", "history"],
        (previous: TrainingAdaptation[] | undefined) => [created, ...(previous ?? [])],
      );
      void queryClient.invalidateQueries({ queryKey: ["training-plan"] });
      void queryClient.invalidateQueries({ queryKey: ["performance"] });
    },
  });

  const generateMutation = useMutation({
    mutationFn: trainingService.generate,
    onSuccess: (newPlan) => {
      queryClient.setQueryData(["training-plan", "current"], newPlan);
      void queryClient.invalidateQueries({ queryKey: ["workouts"] });
      setSelectedWeek(findRelevantWeek(newPlan, today)?.weekNumber ?? 1);
    },
  });

  useEffect(() => {
    if (!plan) {
      setSelectedWeek(null);
      return;
    }
    const current = findRelevantWeek(plan, today);
    setSelectedWeek(current?.weekNumber ?? null);
  }, [plan?.id, today]);

  const week = useMemo(() => {
    if (!plan) {
      return undefined;
    }
    return plan.weeks.find((item) => item.weekNumber === selectedWeek) ?? plan.weeks[0];
  }, [plan, selectedWeek]);

  const nextWorkout = useMemo(() => findNextSession(plan, today), [plan, today]);

  function confirmGenerate() {
    if (!plan) {
      generateMutation.mutate();
      return;
    }
    Alert.alert(
      tr("Generate a new plan?"),
      tr("Your current plan will be replaced. Past runs and workouts stay available."),
      [
        { text: tr("Cancel"), style: "cancel" },
        {
          text: tr("Regenerate"),
          onPress: () => generateMutation.mutate(),
        },
      ],
    );
  }

  if (planQuery.isPending) {
    return (
      <Screen>
        <View style={styles.loading}>
          <ActivityIndicator size="large" color={theme.colors.primary} />
          <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
            {tr("Loading your training plan…")}
          </Text>
        </View>
      </Screen>
    );
  }

  if (!plan && !noPlan) {
    return (
      <Screen>
        <Text variant="headlineSmall" style={styles.title}>
          {tr("Training plan")}
        </Text>
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="titleMedium">{tr("Unable to load your plan")}</Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              {getErrorMessage(planQuery.error, tr("We couldn't load your plan. Please try again."))}
            </Text>
            <Button mode="contained" onPress={() => void planQuery.refetch()}>
              {tr("Retry")}
            </Button>
          </Card.Content>
        </Card>
      </Screen>
    );
  }

  if (!plan) {
    return (
      <Screen>
        <Text variant="headlineSmall" style={styles.title}>
          {tr("Training plan")}
        </Text>
        <Card mode="elevated" style={styles.generateCard}>
          <Card.Content style={styles.cardContent}>
            <View style={[styles.iconCircle, { backgroundColor: theme.colors.primaryContainer }]}>
              <Ionicons name="calendar-outline" size={26} color={theme.colors.primary} />
            </View>
            <Text variant="titleLarge">{tr("Build your first block")}</Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              {tr("Your plan is built from your profile, goals and recovery.")}
            </Text>
            <View style={styles.bulletRow}>
              <Ionicons name="checkmark-circle-outline" size={16} color={theme.colors.primary} />
              <Text variant="bodySmall" style={styles.bulletText}>
                {tr("Weekly structure with easy, quality, long and rest days")}
              </Text>
            </View>
            <View style={styles.bulletRow}>
              <Ionicons name="checkmark-circle-outline" size={16} color={theme.colors.primary} />
              <Text variant="bodySmall" style={styles.bulletText}>
                {tr("Base, development, specific, taper and recovery phases")}
              </Text>
            </View>
            {generateMutation.isError ? (
              <Text variant="bodySmall" style={{ color: theme.colors.error }}>
                {getErrorMessage(generateMutation.error, tr("Unable to generate your plan."))}
              </Text>
            ) : null}
            <Button
              mode="contained"
              icon="sparkles"
              loading={generateMutation.isPending}
              disabled={generateMutation.isPending}
              onPress={confirmGenerate}
              style={styles.actionButton}
              contentStyle={styles.actionButtonContent}
            >
              {tr("Generate my training plan")}
            </Button>
          </Card.Content>
        </Card>
      </Screen>
    );
  }

  const objective =
    OBJECTIVE_OPTIONS.find((option) => option.value === plan.objectiveType)?.label ??
    plan.objectiveType;
  const objectiveShortLabels: Record<string, string> = {
    RUN_FASTER: "Speed",
    IMPROVE_ENDURANCE: "Endurance",
    INCREASE_DISTANCE: "Distance",
    IMPROVE_PACE: "Pace",
    BREAK_RECORD: "PR",
    START_RUNNING: "Start",
    RETURN_TO_RUNNING: "Return",
    RACE_5K: "5K",
    RACE_10K: "10K",
    RACE_HALF_MARATHON: "Half",
    RACE_MARATHON: "Marathon",
  };
  const compactObjective = objectiveShortLabels[plan.objectiveType] ?? objective;
  const progress = calculatePlanProgress(plan, today);
  const selected = week;
  const completedSessions = plan.weeks
    .flatMap((item) => item.workouts)
    .filter((workout) => workout.status === "COMPLETED").length;

  return (
    <Screen>
      <View style={styles.headerRow}>
        <View style={styles.headerText}>
          <Text variant="headlineSmall" style={styles.title}>
            {tr("Training plan")}
          </Text>
          <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
            {objective}
          </Text>
        </View>
        <IconButton
          icon="refresh"
          onPress={confirmGenerate}
          disabled={generateMutation.isPending}
          accessibilityLabel={tr("Regenerate plan")}
        />
      </View>

      {generateMutation.isError ? (
        <Text variant="bodySmall" style={{ color: theme.colors.error }}>
          {getErrorMessage(generateMutation.error, tr("Unable to regenerate your plan."))}
        </Text>
      ) : null}

      <AdaptationPanel
        adaptations={adaptationQuery.data ?? []}
        latest={adaptationQuery.data?.[0]}
        loading={adaptationQuery.isPending}
        error={adaptationQuery.error}
        analyzing={analyzeMutation.isPending}
        analyzeError={analyzeMutation.error}
        historyOpen={showAdaptationHistory}
        onToggleHistory={() => setShowAdaptationHistory((value) => !value)}
        onAnalyze={() => analyzeMutation.mutate()}
      />

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <View style={styles.rowBetween}>
            <View>
              <Text variant="labelMedium" style={styles.eyebrow}>
                {tr("OVERALL PROGRESS")}
              </Text>
              <Text variant="headlineSmall">{progress}%</Text>
            </View>
            <View style={styles.alignEnd}>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {plan.totalWeeks} weeks
              </Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {formatDateRange(plan.startDate, plan.endDate)}
              </Text>
            </View>
          </View>
          <ProgressBar
            progress={progress / 100}
            color={theme.colors.primary}
            style={styles.progressBar}
          />
          <View style={styles.statsRow}>
            <PlanStat
              label={tr("Peak week")}
              value={formatDistance(plan.weeklyMileageTargetKm)}
              wide
            />
            <PlanStat label={tr("Completed")} value={`${completedSessions}`} />
            <PlanStat label={tr("Objective")} value={compactObjective} compact />
          </View>
        </Card.Content>
      </Card>

      {selected ? (
        <>
          <View style={styles.weekHeader}>
            <IconButton
              icon="chevron-left"
              size={24}
              style={styles.weekNavButton}
              disabled={selected.weekNumber <= 1}
              onPress={() => setSelectedWeek(selected.weekNumber - 1)}
              accessibilityLabel="Previous week"
            />
            <View style={styles.weekTitle}>
              <Text variant="titleMedium" numberOfLines={1}>
                Week {selected.weekNumber} of {plan.totalWeeks}
              </Text>
              <Text
                variant="bodySmall"
                numberOfLines={1}
                style={{ color: theme.colors.onSurfaceVariant }}
              >
                {PHASE_LABELS[selected.phase]} · {formatDateRange(selected.startDate, selected.endDate)}
              </Text>
            </View>
            <IconButton
              icon="chevron-right"
              size={24}
              style={styles.weekNavButton}
              disabled={selected.weekNumber >= plan.totalWeeks}
              onPress={() => setSelectedWeek(selected.weekNumber + 1)}
              accessibilityLabel="Next week"
            />
          </View>

          <View style={styles.weekMetaRow}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("This week")} · {formatDistance(selected.targetDistanceKm)} planned ·{" "}
              {selected.targetSessions} {tr("sessions")}
            </Text>
            {weekContainsToday(selected, today) ? (
              <View style={[styles.badge, { backgroundColor: theme.colors.primaryContainer }]}>
                <Text variant="labelSmall" style={{ color: theme.colors.onPrimaryContainer }}>
                  {tr("Current week")}
                </Text>
              </View>
            ) : null}
          </View>

          <View style={styles.workoutList}>
            {selected.workouts.map((workout) => (
              <WorkoutRow
                key={workout.id}
                workout={workout}
                isToday={workout.scheduledDate === today}
                onPress={() =>
                  workout.workoutType === "REST_DAY"
                    ? undefined
                    : router.push(`/workout/${workout.id}`)
                }
              />
            ))}
          </View>
        </>
      ) : null}

      {nextWorkout ? (
        <Card
          mode="contained"
          style={styles.nextCard}
          onPress={() => router.push(`/workout/${nextWorkout.id}`)}
        >
          <Card.Content style={styles.nextContent}>
            <View style={styles.nextText}>
              <Text variant="labelSmall" style={styles.eyebrow}>
                {tr(`NEXT SESSION · ${formatShortDate(nextWorkout.scheduledDate).toUpperCase()}`)}
              </Text>
              <Text variant="titleMedium">{WORKOUT_LABELS[nextWorkout.workoutType]}</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {workoutSummary(nextWorkout)}
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={22} color={theme.colors.onSurfaceVariant} />
          </Card.Content>
        </Card>
      ) : null}
    </Screen>
  );
}

function AdaptationPanel({
  adaptations,
  latest,
  loading,
  error,
  analyzing,
  analyzeError,
  historyOpen,
  onToggleHistory,
  onAnalyze,
}: {
  adaptations: TrainingAdaptation[];
  latest?: TrainingAdaptation;
  loading: boolean;
  error: unknown;
  analyzing: boolean;
  analyzeError: unknown;
  historyOpen: boolean;
  onToggleHistory: () => void;
  onAnalyze: () => void;
}) {
  const theme = useTheme();
  const decisionColor =
    latest?.decision === "PROGRESS"
      ? theme.colors.primary
      : latest?.decision === "RECOVER" || latest?.decision === "REDUCE"
        ? theme.colors.secondary
        : theme.colors.tertiary;

  return (
    <Card mode="elevated">
      <Card.Content style={styles.cardContent}>
        <View style={styles.rowBetween}>
          <View>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("ADAPTIVE TRAINING")}
            </Text>
            <Text variant="titleMedium">
              {latest ? tr(ADAPTATION_LABELS[latest.decision]) : tr("Waiting for recent feedback")}
            </Text>
          </View>
          <View style={[styles.adaptationIcon, { backgroundColor: theme.colors.surfaceVariant }]}>
            <Ionicons
              name={latest ? ADAPTATION_ICONS[latest.decision] : "analytics-outline"}
              size={22}
              color={latest ? decisionColor : theme.colors.onSurfaceVariant}
            />
          </View>
        </View>

        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          {latest
            ? tr(ADAPTATION_DESCRIPTIONS[latest.decision])
            : tr("Log a workout and how you felt. PacePilot reviews your effort, pace and recovery before adjusting your plan.")}
        </Text>

        {latest ? (
          <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {formatShortDate(latest.createdAt)} · {tr("Plan updated")}
          </Text>
        ) : null}

        {loading ? <Text variant="bodySmall">{tr("Updating your plan…")}</Text> : null}
        {error ? (
          <Text variant="bodySmall" style={{ color: theme.colors.error }}>
            {tr("We couldn't load your plan updates. Please try again.")}
          </Text>
        ) : null}
        {analyzeError ? (
          <Text variant="bodySmall" style={{ color: theme.colors.error }}>
            {tr("We couldn't update your plan. Please try again.")}
          </Text>
        ) : null}

        <View style={styles.actionRow}>
          <Button
            mode="contained"
            icon="pulse"
            loading={analyzing}
            disabled={analyzing}
            onPress={onAnalyze}
            style={styles.flexButton}
          >
            {tr("Analyze now")}
          </Button>
          {adaptations.length > 1 ? (
              <Button mode="outlined" style={styles.flexButton} onPress={onToggleHistory}>
                {historyOpen
                  ? tr("Hide past updates")
                  : `${tr("Past updates")} (${adaptations.length})`}
              </Button>
          ) : null}
        </View>

        {historyOpen
          ? adaptations.slice(1).map((adaptation) => (
              <View
                key={adaptation.id}
                style={[styles.historyRow, { borderColor: theme.colors.outlineVariant }]}
              >
                <Text variant="titleSmall">{tr(ADAPTATION_LABELS[adaptation.decision])}</Text>
                <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  {formatShortDate(adaptation.createdAt)} ·{" "}
                  {tr(ADAPTATION_DESCRIPTIONS[adaptation.decision])}
                </Text>
              </View>
            ))
          : null}
      </Card.Content>
    </Card>
  );
}

function WorkoutRow({
  workout,
  isToday,
  onPress,
}: {
  workout: Workout;
  isToday: boolean;
  onPress: () => void;
}) {
  const theme = useTheme();
  const isRest = workout.workoutType === "REST_DAY";
  const completed = workout.status === "COMPLETED";
  const date = parseIsoDate(workout.scheduledDate);

  return (
    <Card
      mode={isToday ? "contained" : "elevated"}
      style={[
        styles.workoutCard,
        isToday ? { backgroundColor: theme.colors.primaryContainer } : undefined,
        isRest ? styles.restCard : undefined,
      ]}
      onPress={onPress}
      disabled={isRest}
    >
      <Card.Content style={styles.workoutContent}>
        <View style={styles.dateColumn}>
          <Text
            variant="labelSmall"
            style={{ color: isToday ? theme.colors.onPrimaryContainer : theme.colors.onSurfaceVariant }}
          >
            {date?.toLocaleDateString(undefined, { weekday: "short" }).toUpperCase() ?? "—"}
          </Text>
          <Text
            variant="titleLarge"
            style={{ color: isToday ? theme.colors.onPrimaryContainer : theme.colors.onSurface }}
          >
            {date ? date.getDate() : "—"}
          </Text>
        </View>
        <View
          style={[
            styles.workoutIcon,
            {
              backgroundColor: isRest
                ? theme.colors.surfaceVariant
                : theme.colors.secondaryContainer,
            },
          ]}
        >
          <Ionicons
            name={WORKOUT_ICONS[workout.workoutType]}
            size={20}
            color={isRest ? theme.colors.onSurfaceVariant : theme.colors.secondary}
          />
        </View>
        <View style={styles.workoutBody}>
          <View style={styles.workoutTitleRow}>
            <Text variant="titleSmall">{WORKOUT_LABELS[workout.workoutType]}</Text>
            {completed ? (
              <Ionicons name="checkmark-circle" size={16} color={theme.colors.primary} />
            ) : null}
          </View>
          <Text
            variant="bodySmall"
            numberOfLines={1}
            style={{ color: theme.colors.onSurfaceVariant }}
          >
            {workoutSummary(workout)}
          </Text>
          {!isRest ? (
            <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
              {INTENSITY_LABELS[workout.intensity]} effort
            </Text>
          ) : null}
        </View>
        {!isRest ? (
          <Ionicons name="chevron-forward" size={18} color={theme.colors.onSurfaceVariant} />
        ) : null}
      </Card.Content>
    </Card>
  );
}

function PlanStat({
  label,
  value,
  compact,
  wide,
}: {
  label: string;
  value: string;
  compact?: boolean;
  wide?: boolean;
}) {
  const theme = useTheme();
  return (
    <View style={[styles.stat, wide && styles.statWide]}>
      <Text
        variant={compact ? "titleSmall" : "headlineSmall"}
        numberOfLines={compact ? 1 : 2}
        adjustsFontSizeToFit
        minimumFontScale={0.8}
        style={{ color: theme.colors.onSurface }}
      >
        {value}
      </Text>
      <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
        {label}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  loading: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: spacing.md,
    paddingVertical: spacing.xxl,
  },
  title: {
    fontWeight: "800",
    letterSpacing: -0.3,
  },
  headerRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  headerText: {
    flex: 1,
  },
  cardContent: {
    gap: spacing.sm,
  },
  generateCard: {
    borderRadius: radius.lg,
  },
  iconCircle: {
    width: 52,
    height: 52,
    borderRadius: 18,
    alignItems: "center",
    justifyContent: "center",
  },
  bulletRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
  },
  bulletText: {
    flex: 1,
  },
  actionButton: {
    marginTop: spacing.sm,
    borderRadius: radius.md,
  },
  actionButtonContent: {
    paddingVertical: spacing.sm,
  },
  actionRow: {
    flexDirection: "row",
    gap: spacing.sm,
  },
  flexButton: {
    flex: 1,
    borderRadius: 12,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "flex-start",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  adaptationIcon: {
    width: 42,
    height: 42,
    borderRadius: 14,
    alignItems: "center",
    justifyContent: "center",
  },
  adaptationChange: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
  },
  adaptationChangeText: {
    flex: 1,
  },
  historyRow: {
    borderTopWidth: 1,
    paddingTop: spacing.sm,
    gap: 2,
  },
  alignEnd: {
    alignItems: "flex-end",
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  progressBar: {
    height: 8,
    borderRadius: radius.pill,
  },
  statsRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    gap: spacing.sm,
    paddingTop: spacing.xs,
  },
  stat: {
    flex: 1,
    gap: 2,
    minWidth: 0,
  },
  statWide: {
    flex: 1.3,
  },
  weekHeader: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.xs,
    marginTop: spacing.sm,
  },
  weekNavButton: {
    margin: 0,
    marginTop: -spacing.xs,
    width: 36,
    height: 36,
  },
  weekTitle: {
    flex: 1,
    alignItems: "center",
    gap: 2,
    minWidth: 0,
    paddingHorizontal: spacing.xs,
  },
  weekMetaRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  badge: {
    paddingVertical: 3,
    paddingHorizontal: spacing.sm,
    borderRadius: radius.pill,
  },
  workoutList: {
    gap: spacing.sm,
  },
  workoutCard: {
    borderRadius: radius.md,
  },
  restCard: {
    opacity: 0.82,
  },
  workoutContent: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    paddingVertical: spacing.xs,
  },
  dateColumn: {
    width: 44,
    alignItems: "center",
  },
  workoutIcon: {
    width: 38,
    height: 38,
    borderRadius: 14,
    alignItems: "center",
    justifyContent: "center",
  },
  workoutBody: {
    flex: 1,
    gap: 1,
  },
  workoutTitleRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.xs,
  },
  nextCard: {
    borderRadius: radius.md,
  },
  nextContent: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
  },
  nextText: {
    flex: 1,
    gap: 2,
  },
});
