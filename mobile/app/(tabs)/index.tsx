import { useCallback } from "react";
import { Ionicons } from "@expo/vector-icons";
import { useQuery } from "@tanstack/react-query";
import { LinearGradient } from "expo-linear-gradient";
import { useFocusEffect, useRouter } from "expo-router";
import { StyleSheet, View } from "react-native";
import {
  Button,
  Card,
  IconButton,
  ProgressBar,
  Text,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import { API_URL } from "@/constants/config";
import {
  ADAPTATION_ICONS,
  ADAPTATION_LABELS,
} from "@/features/adaptation/catalog";
import { DAY_OPTIONS, OBJECTIVE_OPTIONS } from "@/features/onboarding/catalog";
import { PHASE_LABELS, WORKOUT_LABELS } from "@/features/training/catalog";
import {
  findNextSession,
  findRelevantWeek,
  findTodayWorkout,
  weekContainsToday,
  workoutSummary,
} from "@/features/training/plan-utils";
import { adaptationService } from "@/services/adaptation-service";
import { api } from "@/services/api";
import { coachService } from "@/services/coach-service";
import { getErrorMessage } from "@/services/http-error";
import { performanceService } from "@/services/performance-service";
import { trainingService } from "@/services/training-service";
import { useAuthStore } from "@/stores/auth-store";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { heroGradient, radius, spacing } from "@/theme";
import type { HealthResponse } from "@/types/health";
import type { DistanceLabel } from "@/types/performance";
import {
  formatClock,
  formatDistance,
  formatPace,
  formatPercent,
  formatShortDate,
  getGreeting,
  todayIsoDate,
} from "@/utils/format";

const RECORD_LABELS: Record<DistanceLabel, string> = {
  ONE_K: "1K",
  FIVE_K: "5K",
  TEN_K: "10K",
  HALF_MARATHON: "Half",
  MARATHON: "Marathon",
  OTHER: "Other",
};

export default function HomeScreen() {
  const theme = useTheme();
  const router = useRouter();
  const user = useAuthStore((state) => state.user);
  const profile = useOnboardingStore((state) => state.data);
  const firstName = user?.fullName.trim().split(/\s+/)[0] ?? "Runner";
  const objectiveLabels = profile.objectives
    .map((value) => OBJECTIVE_OPTIONS.find((option) => option.value === value)?.label)
    .filter((label): label is string => Boolean(label));
  const trainingDaysLabel = profile.preferredTrainingDays
    .map((value) => DAY_OPTIONS.find((option) => option.value === value)?.label)
    .filter((label): label is string => Boolean(label))
    .join(", ");
  const experienceLabel = profile.experienceLevel
    ? profile.experienceLevel.charAt(0) + profile.experienceLevel.slice(1).toLowerCase()
    : "—";

  const health = useQuery({
    queryKey: ["health"],
    queryFn: async () => {
      const { data } = await api.get<HealthResponse>("/health");
      return data;
    },
    retry: 1,
    staleTime: 30_000,
  });

  const planQuery = useQuery({
    queryKey: ["training-plan", "current"],
    queryFn: trainingService.current,
    retry: false,
  });

  const performanceQuery = useQuery({
    queryKey: ["performance", "summary", "30D"],
    queryFn: () => performanceService.summary("30D"),
    staleTime: 20_000,
    retry: false,
  });

  const coachStatusQuery = useQuery({
    queryKey: ["coach", "status"],
    queryFn: coachService.status,
    staleTime: 60_000,
    retry: false,
  });

  const adaptationQuery = useQuery({
    queryKey: ["adaptation", "history", 1],
    queryFn: () => adaptationService.history(1),
    enabled: Boolean(planQuery.data),
    staleTime: 30_000,
    retry: false,
  });

  const refetchPerformance = performanceQuery.refetch;
  useFocusEffect(
    useCallback(() => {
      void refetchPerformance();
    }, [refetchPerformance]),
  );

  const plan = planQuery.data;
  const performance = performanceQuery.data;
  const latestAdaptation = adaptationQuery.data?.[0];
  const latestInsight = performance?.insights[0];
  const records = performance?.personalRecords.slice(0, 3) ?? [];
  const today = todayIsoDate();
  const currentWeek = plan ? findRelevantWeek(plan, today) : undefined;
  const todayWorkout = findTodayWorkout(plan, today);
  const nextWorkout = findNextSession(plan, today);
  const completedSessions =
    currentWeek?.workouts.filter((workout) => workout.status === "COMPLETED").length ?? 0;
  const plannedSessions = currentWeek?.targetSessions ?? 0;
  const weekProgress = plannedSessions > 0 ? completedSessions / plannedSessions : 0;
  const planObjectiveLabel = plan
    ? (OBJECTIVE_OPTIONS.find((option) => option.value === plan.objectiveType)?.label ??
      plan.objectiveType)
    : null;

  const backendOnline = health.data?.status === "UP";
  const backendLabel = health.isPending
    ? "Checking backend…"
    : backendOnline
      ? "Backend connected"
      : "Backend unreachable";
  const backendIcon = backendOnline
    ? "checkmark-circle"
    : health.isPending
      ? "sync"
      : "alert-circle";
  const backendColor = backendOnline
    ? theme.colors.primary
    : health.isPending
      ? theme.colors.onSurfaceVariant
      : theme.colors.error;
  const insightColor =
    latestInsight?.tone === "WARNING"
      ? theme.colors.error
      : latestInsight?.tone === "POSITIVE"
        ? theme.colors.primary
        : theme.colors.tertiary;

  return (
    <Screen>
      <View style={styles.headerRow}>
        <View style={styles.headerText}>
          <Text variant="labelMedium" style={{ color: theme.colors.primary, letterSpacing: 1.6 }}>
            PACEPILOT AI
          </Text>
          <Text variant="headlineMedium" style={styles.greeting}>
            {getGreeting()}, {firstName}
          </Text>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {planObjectiveLabel
              ? `Current objective · ${planObjectiveLabel}`
              : objectiveLabels[0]
                ? `Goal · ${objectiveLabels[0]}`
                : "Set your goal to begin"}
          </Text>
        </View>
        <IconButton
          icon="account-circle-outline"
          size={34}
          onPress={() => router.push("/profile")}
          accessibilityLabel="Open profile"
        />
      </View>

      <LinearGradient
        colors={heroGradient(theme.dark)}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={styles.hero}
      >
        <Text variant="labelSmall" style={styles.heroEyebrow}>
          ADAPTIVE COACHING
        </Text>
        <Text variant="headlineSmall" style={styles.heroTitle}>
          {plan && currentWeek
            ? `Week ${currentWeek.weekNumber} of ${plan.totalWeeks}`
            : "Your runner profile is ready"}
        </Text>
        <Text variant="bodyMedium" style={styles.heroBody}>
          {plan && currentWeek
            ? `${PHASE_LABELS[currentWeek.phase]} · ${formatDistance(currentWeek.targetDistanceKm)} planned across ${currentWeek.targetSessions} sessions. ${
                nextWorkout
                  ? `Next up: ${WORKOUT_LABELS[nextWorkout.workoutType]} on ${formatShortDate(nextWorkout.scheduledDate)}.`
                  : "Your plan is complete."
              }`
            : "PacePilot has your goals, personal records, availability and recovery baseline. Generate a real multi-week plan calculated from those values."}
        </Text>
        <View style={styles.heroBadge}>
          <Ionicons
            name={plan ? "calendar-outline" : "checkmark-circle-outline"}
            size={14}
            color="#EFFFF7"
          />
          <Text variant="labelSmall" style={styles.heroBadgeText}>
            {plan ? "Training plan active · Adaptive coaching on" : "Onboarding complete · Ready to plan"}
          </Text>
        </View>
        <Button
          mode="contained"
          icon={plan ? "calendar-outline" : "sparkles"}
          buttonColor="#EFFFF7"
          textColor="#042018"
          style={styles.heroButton}
          onPress={() => router.push("/training")}
        >
          {plan ? "View training plan" : "Generate training plan"}
        </Button>
      </LinearGradient>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <View style={styles.rowBetween}>
            <View style={styles.row}>
              <Ionicons name={backendIcon} size={20} color={backendColor} />
              <Text variant="titleSmall">{backendLabel}</Text>
            </View>
            <Button
              compact
              mode="text"
              onPress={() => void health.refetch()}
              loading={health.isFetching}
            >
              Retry
            </Button>
          </View>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {health.isError
              ? getErrorMessage(health.error, "Cannot reach the API.")
              : `API: ${API_URL}`}
          </Text>
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            RUNNER PROFILE
          </Text>
          <ProfileRow label="Experience" value={experienceLabel} />
          <ProfileRow
            label="Training days"
            value={
              trainingDaysLabel
                ? `${trainingDaysLabel} · ${profile.trainingDaysPerWeek ?? trainingDaysLabel.split(",").length}/week`
                : "—"
            }
          />
          <ProfileRow
            label="Recovery"
            value={
              profile.recoveryStatus
                ? profile.recoveryStatus.charAt(0) +
                  profile.recoveryStatus.slice(1).toLowerCase()
                : "—"
            }
          />
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {objectiveLabels.length > 0
              ? `Goals: ${objectiveLabels.join(", ")}`
              : "No objectives saved."}
          </Text>
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            THIS WEEK
          </Text>
          <Text variant="titleMedium">
            {currentWeek
              ? weekContainsToday(currentWeek, today)
                ? `Week ${currentWeek.weekNumber} · ${PHASE_LABELS[currentWeek.phase]}`
                : `Week ${currentWeek.weekNumber} starts ${formatShortDate(currentWeek.startDate)}`
              : "Weekly progress starts with your plan"}
          </Text>
          <View style={styles.statsRow}>
            <Stat label="Completed" value={currentWeek ? `${completedSessions}` : "—"} />
            <Stat label="Planned" value={currentWeek ? `${plannedSessions}` : "—"} />
            <Stat
              label="Mileage"
              value={currentWeek ? formatDistance(currentWeek.targetDistanceKm) : "—"}
            />
          </View>
          {currentWeek ? (
            <ProgressBar
              progress={weekProgress}
              color={theme.colors.primary}
              style={styles.progressBar}
            />
          ) : null}
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {currentWeek
              ? "Completed counts come from persisted workout results; no placeholder metrics."
              : "Generate a plan to see real weekly targets from your runner profile."}
          </Text>
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <View style={styles.rowBetween}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              TODAY
            </Text>
            <View style={[styles.badge, { backgroundColor: theme.colors.surfaceVariant }]}>
              <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {todayWorkout
                  ? todayWorkout.workoutType === "REST_DAY"
                    ? "Rest day"
                    : `${PHASE_LABELS[todayWorkout.phase]} · Week ${todayWorkout.weekNumber}`
                  : plan
                    ? "Outside plan dates"
                    : "No plan yet"}
              </Text>
            </View>
          </View>
          <Text variant="titleLarge">
            {todayWorkout ? WORKOUT_LABELS[todayWorkout.workoutType] : "Nothing scheduled"}
          </Text>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {todayWorkout
              ? todayWorkout.workoutType === "REST_DAY"
                ? (todayWorkout.purpose ?? "Recovery and adaptation.")
                : workoutSummary(todayWorkout)
              : "Your daily workout — type, distance, target pace and instructions — appears here once a training plan exists."}
          </Text>
          {todayWorkout && todayWorkout.workoutType !== "REST_DAY" ? (
            <View style={styles.actionRow}>
              <Button
                mode="contained"
                icon="navigate"
                style={styles.flexButton}
                onPress={() =>
                  todayWorkout.status === "COMPLETED"
                    ? router.push("/run")
                    : router.push({
                        pathname: "/run/tracking",
                        params: { plannedWorkoutId: todayWorkout.id },
                      })
                }
              >
                {todayWorkout.status === "COMPLETED" ? "Review run" : "Start workout"}
              </Button>
              <Button
                mode="outlined"
                icon="arrow-right"
                style={styles.flexButton}
                onPress={() => router.push(`/workout/${todayWorkout.id}`)}
              >
                Details
              </Button>
            </View>
          ) : (
            <Button
              mode={plan ? "outlined" : "contained"}
              icon={plan ? "calendar-outline" : "sparkles"}
              style={styles.cardButton}
              onPress={() => router.push("/training")}
            >
              {plan ? "Open training plan" : "Generate training plan"}
            </Button>
          )}
        </Card.Content>
      </Card>

      {nextWorkout && nextWorkout.id !== todayWorkout?.id ? (
        <Card
          mode="contained"
          style={styles.nextCard}
          onPress={() => router.push(`/workout/${nextWorkout.id}`)}
        >
          <Card.Content style={styles.nextContent}>
            <View style={[styles.nextIcon, { backgroundColor: theme.colors.secondaryContainer }]}>
              <Ionicons name="flag-outline" size={18} color={theme.colors.secondary} />
            </View>
            <View style={styles.nextText}>
              <Text variant="labelSmall" style={styles.eyebrow}>
                NEXT SESSION · {formatShortDate(nextWorkout.scheduledDate).toUpperCase()}
              </Text>
              <Text variant="titleMedium">{WORKOUT_LABELS[nextWorkout.workoutType]}</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {workoutSummary(nextWorkout)}
              </Text>
            </View>
            <Ionicons name="chevron-forward" size={20} color={theme.colors.onSurfaceVariant} />
          </Card.Content>
        </Card>
      ) : null}

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            PERFORMANCE · 30 DAYS
          </Text>
          {performanceQuery.isPending ? (
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              Calculating your real training metrics…
            </Text>
          ) : performanceQuery.isError ? (
            <>
              <Text variant="titleSmall">Performance is unavailable</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {getErrorMessage(performanceQuery.error, "Could not load performance data.")}
              </Text>
              <Button compact mode="text" onPress={() => void performanceQuery.refetch()}>
                Retry
              </Button>
            </>
          ) : performance ? (
            <>
              <View style={styles.rowBetween}>
                <Text variant="titleMedium">
                  {performance.runCount > 0
                    ? `${performance.runCount} run${performance.runCount === 1 ? "" : "s"} · ${formatDistance(performance.totalDistanceKm)}`
                    : "No runs in this period"}
                </Text>
                <Ionicons
                  name="stats-chart-outline"
                  size={20}
                  color={theme.colors.primary}
                />
              </View>
              <View style={styles.statsRow}>
                <Stat label="Avg pace" value={formatPace(performance.avgPaceSecPerKm)} />
                <Stat
                  label="Recovery"
                  value={
                    performance.avgRecovery == null
                      ? "—"
                      : `${performance.avgRecovery}/10`
                  }
                />
                <Stat
                  label="Consistency"
                  value={
                    performance.consistencyPct == null
                      ? "—"
                      : formatPercent(performance.consistencyPct)
                  }
                />
              </View>
              {latestInsight ? (
                <View
                  style={[
                    styles.insight,
                    {
                      borderLeftColor: insightColor,
                      backgroundColor: theme.colors.surfaceVariant,
                    },
                  ]}
                >
                  <Text variant="titleSmall">{latestInsight.title}</Text>
                  <Text
                    variant="bodySmall"
                    style={{ color: theme.colors.onSurfaceVariant }}
                  >
                    {latestInsight.message}
                  </Text>
                </View>
              ) : null}
              <Button
                mode="text"
                icon="chart-line"
                style={styles.cardButton}
                onPress={() => router.push("/progress")}
              >
                Open progress
              </Button>
            </>
          ) : null}
        </Card.Content>
      </Card>

      {records.length > 0 ? (
        <Card mode="elevated" style={styles.card}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              PERSONAL RECORDS
            </Text>
            {records.map((record) => (
              <View key={record.id} style={styles.rowBetween}>
                <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
                  {RECORD_LABELS[record.distanceLabel]}
                </Text>
                <Text variant="titleSmall">{formatClock(record.timeSeconds)}</Text>
              </View>
            ))}
            <Button
              mode="text"
              icon="trophy-outline"
              style={styles.cardButton}
              onPress={() => router.push("/progress")}
            >
              All records
            </Button>
          </Card.Content>
        </Card>
      ) : null}

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            ADAPTIVE TRAINING
          </Text>
          {latestAdaptation ? (
            <>
              <View style={styles.row}>
                <Ionicons
                  name={ADAPTATION_ICONS[latestAdaptation.decision]}
                  size={20}
                  color={theme.colors.primary}
                />
                <Text variant="titleMedium">
                  {ADAPTATION_LABELS[latestAdaptation.decision]}
                </Text>
              </View>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {latestAdaptation.reason}
              </Text>
              {latestAdaptation.parametersChanged.length > 0 ? (
                <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  {latestAdaptation.parametersChanged.length} planned parameter
                  {latestAdaptation.parametersChanged.length === 1 ? "" : "s"} updated.
                </Text>
              ) : null}
            </>
          ) : (
            <>
              <Text variant="titleMedium">
                {plan ? "Plan is being monitored" : "Adaptation starts with a plan"}
              </Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {plan
                  ? "Open Training to run an adaptation review from your latest recovery feedback."
                  : "Generate a plan, then recorded runs and recovery feedback drive deterministic plan adjustments."}
              </Text>
            </>
          )}
          <Button
            mode="outlined"
            icon="swap-vertical"
            style={styles.cardButton}
            onPress={() => router.push("/training")}
          >
            {plan ? "Review adaptation" : "Open training"}
          </Button>
        </Card.Content>
      </Card>

      <Card mode="contained" style={styles.coachCard} onPress={() => router.push("/coach")}>
        <Card.Content style={styles.nextContent}>
          <View style={[styles.nextIcon, { backgroundColor: theme.colors.primaryContainer }]}>
            <Ionicons name="sparkles" size={18} color={theme.colors.primary} />
          </View>
          <View style={styles.nextText}>
            <Text variant="labelSmall" style={styles.eyebrow}>
              AI COACH
            </Text>
            <Text variant="titleMedium">
              {coachStatusQuery.data?.configured
                ? "Ask about your real training"
                : "Coach setup required"}
            </Text>
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              {coachStatusQuery.data?.configured
                ? "Profile, plan, runs, recovery and trends available through backend tools."
                : "Start the local open-source AI service to enable coaching."}
            </Text>
          </View>
          <Ionicons name="chevron-forward" size={20} color={theme.colors.onSurfaceVariant} />
        </Card.Content>
      </Card>
    </Screen>
  );
}

function ProfileRow({ label, value }: { label: string; value: string }) {
  const theme = useTheme();
  return (
    <View style={styles.rowBetween}>
      <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
        {label}
      </Text>
      <Text variant="bodyMedium" style={styles.profileValue}>
        {value}
      </Text>
    </View>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  const theme = useTheme();
  return (
    <View style={styles.stat}>
      <Text variant="headlineSmall" style={{ color: theme.colors.onSurface }}>
        {value}
      </Text>
      <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
        {label}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  headerRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  headerText: {
    flex: 1,
  },
  greeting: {
    fontWeight: "800",
    letterSpacing: -0.4,
    marginTop: 2,
  },
  hero: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    gap: spacing.sm,
    overflow: "hidden",
  },
  heroEyebrow: {
    color: "rgba(239, 255, 247, 0.72)",
    letterSpacing: 1.6,
    fontWeight: "700",
  },
  heroTitle: {
    color: "#FFFFFF",
    fontWeight: "800",
  },
  heroBody: {
    color: "rgba(239, 255, 247, 0.85)",
    lineHeight: 21,
  },
  heroBadge: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.xs,
    alignSelf: "flex-start",
    backgroundColor: "rgba(255, 255, 255, 0.16)",
    paddingVertical: spacing.xs,
    paddingHorizontal: spacing.sm,
    borderRadius: radius.pill,
    marginTop: spacing.xs,
  },
  heroBadgeText: {
    color: "#EFFFF7",
    fontWeight: "600",
  },
  heroButton: {
    alignSelf: "flex-start",
    marginTop: spacing.xs,
    borderRadius: 12,
  },
  progressBar: {
    height: 8,
    borderRadius: radius.pill,
  },
  nextCard: {
    borderRadius: radius.md,
  },
  nextContent: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
  },
  nextIcon: {
    width: 38,
    height: 38,
    borderRadius: 14,
    alignItems: "center",
    justifyContent: "center",
  },
  nextText: {
    flex: 1,
    gap: 2,
  },
  card: {
    borderRadius: radius.md,
  },
  coachCard: {
    borderRadius: radius.md,
  },
  cardContent: {
    gap: spacing.sm,
  },
  insight: {
    borderLeftWidth: 3,
    borderRadius: radius.sm,
    padding: spacing.md,
    gap: spacing.xs,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  row: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    flexShrink: 1,
  },
  profileValue: {
    flexShrink: 1,
    flex: 1,
    textAlign: "right",
    fontWeight: "600",
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  statsRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    gap: spacing.sm,
    paddingVertical: spacing.sm,
  },
  stat: {
    flex: 1,
    alignItems: "center",
    gap: 2,
  },
  badge: {
    paddingVertical: 3,
    paddingHorizontal: spacing.sm,
    borderRadius: radius.pill,
  },
  cardButton: {
    marginTop: spacing.xs,
    alignSelf: "flex-start",
    borderRadius: 12,
  },
  actionRow: {
    flexDirection: "row",
    gap: spacing.sm,
    marginTop: spacing.xs,
  },
  flexButton: {
    flex: 1,
    borderRadius: 12,
  },
});
