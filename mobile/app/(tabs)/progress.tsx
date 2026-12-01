import { tr } from "@/i18n";
import { useCallback, useState } from "react";
import { Ionicons } from "@expo/vector-icons";
import { useQuery } from "@tanstack/react-query";
import { LinearGradient } from "expo-linear-gradient";
import { useFocusEffect } from "expo-router";
import { StyleSheet, View } from "react-native";
import {
  ActivityIndicator,
  Button,
  Card,
  Chip,
  IconButton,
  ProgressBar,
  Text,
  useTheme,
  type MD3Theme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import { PaceChart, VolumeChart } from "@/features/progress/ProgressCharts";
import { WORKOUT_LABELS } from "@/features/training/catalog";
import { getErrorMessage } from "@/services/http-error";
import { performanceService } from "@/services/performance-service";
import { heroGradient, radius, spacing } from "@/theme";
import type {
  DistanceLabel,
  InsightTone,
  PerformanceInsight,
  PerformanceRange,
  PersonalRecord,
  WorkoutComparison,
} from "@/types/performance";
import {
  formatClock,
  formatDateRange,
  formatDistance,
  formatDuration,
  formatPace,
  formatPercent,
  formatShortDate,
} from "@/utils/format";

const RANGE_OPTIONS: { value: PerformanceRange; label: string }[] = [
  { value: "7D", label: tr("7 days") },
  { value: "30D", label: tr("30 days") },
  { value: "3M", label: tr("3 months") },
  { value: "6M", label: tr("6 months") },
  { value: "ALL", label: tr("All time") },
];

const RECORD_LABELS: Record<DistanceLabel, string> = {
  ONE_K: tr("1K"),
  FIVE_K: tr("5K"),
  TEN_K: tr("10K"),
  HALF_MARATHON: tr("Half marathon"),
  MARATHON: tr("Marathon"),
  OTHER: tr("Other"),
};

export default function ProgressScreen() {
  const theme = useTheme();
  const [range, setRange] = useState<PerformanceRange>("30D");

  const summaryQuery = useQuery({
    queryKey: ["performance", "summary", range],
    queryFn: () => performanceService.summary(range),
    staleTime: 20_000,
    placeholderData: (previous) => previous,
  });

  const trendsQuery = useQuery({
    queryKey: ["performance", "trends", range],
    queryFn: () => performanceService.trends(range),
    staleTime: 20_000,
    placeholderData: (previous) => previous,
  });

  const refetchSummary = summaryQuery.refetch;
  const refetchTrends = trendsQuery.refetch;

  const refetch = useCallback(() => {
    void refetchSummary();
    void refetchTrends();
  }, [refetchSummary, refetchTrends]);

  useFocusEffect(
    useCallback(() => {
      void refetchSummary();
      void refetchTrends();
    }, [refetchSummary, refetchTrends]),
  );

  const summary = summaryQuery.data;
  const trends = trendsQuery.data;

  if (summaryQuery.isPending) {
    return (
      <Screen>
        <View style={styles.loading}>
          <ActivityIndicator size="large" color={theme.colors.primary} />
          <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
            {tr("Calculating performance from your recorded runs…")}
          </Text>
        </View>
      </Screen>
    );
  }

  if (!summary) {
    return (
      <Screen>
        <Text variant="headlineSmall" style={styles.title}>
          {tr("Progress")}
        </Text>
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="titleMedium">{tr("Unable to load performance")}</Text>
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              {getErrorMessage(summaryQuery.error, tr("We couldn't load your progress. Please try again."))}
            </Text>
            <Button mode="contained" onPress={refetch}>
              {tr("Retry")}
            </Button>
          </Card.Content>
        </Card>
      </Screen>
    );
  }

  const hasRuns = summary.runCount > 0;
  const previousDelta = summary.totalDistanceKm - summary.previousPeriod.distanceKm;
  const consistency =
    summary.consistencyPct == null ? null : Math.min(100, Number(summary.consistencyPct));
  const completion =
    summary.distanceCompletionPct == null
      ? null
      : Math.max(0, Math.min(100, Number(summary.distanceCompletionPct)));

  return (
    <Screen>
      <View style={styles.headerRow}>
        <View style={styles.headerText}>
          <Text variant="headlineSmall" style={styles.title}>
            {tr("Progress")}
          </Text>
          <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
            {formatDateRange(summary.from, summary.to)}
          </Text>
        </View>
        <IconButton
          icon="refresh"
          onPress={refetch}
          loading={summaryQuery.isFetching || trendsQuery.isFetching}
          accessibilityLabel={tr("Refresh performance")}
        />
      </View>

      <View style={styles.filterRow}>
        {RANGE_OPTIONS.map((option) => (
          <Chip
            key={option.value}
            compact
            selected={range === option.value}
            showSelectedCheck={false}
            onPress={() => setRange(option.value)}
          >
            {option.label}
          </Chip>
        ))}
      </View>

      <LinearGradient
        colors={heroGradient(theme.dark)}
        start={{ x: 0, y: 0 }}
        end={{ x: 1, y: 1 }}
        style={styles.hero}
      >
        <Text variant="labelSmall" style={styles.heroEyebrow}>
          {tr("DISTANCE IN SELECTED PERIOD")}
        </Text>
        <Text variant="displaySmall" style={styles.heroValue}>
          {summary.totalDistanceKm.toFixed(1)} km
        </Text>
        <View style={styles.heroRow}>
          <HeroMetric label={tr("Runs")} value={`${summary.runCount}`} />
          <HeroMetric label={tr("Avg pace")} value={formatPace(summary.avgPaceSecPerKm)} />
          <HeroMetric label={tr("Longest")} value={formatDistance(summary.longestRunKm)} />
        </View>
        {summary.previousPeriod.runCount > 0 ? (
          <View style={styles.heroBadge}>
            <Ionicons
              name={previousDelta >= 0 ? "trending-up" : "trending-down"}
              size={14}
              color="#EFFFF7"
            />
            <Text variant="labelSmall" style={styles.heroBadgeText}>
              {previousDelta >= 0 ? "+" : ""}
              {previousDelta.toFixed(1)} km vs previous period
            </Text>
          </View>
        ) : (
          <Text variant="bodySmall" style={styles.heroHint}>
            Previous period has no recorded distance yet.
          </Text>
        )}
      </LinearGradient>

      <View style={styles.twoColumn}>
        <Card mode="elevated" style={styles.flexCard}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("THIS WEEK")}
            </Text>
            <Text variant="headlineSmall">{formatDistance(summary.currentWeekDistanceKm)}</Text>
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              This month · {formatDistance(summary.currentMonthDistanceKm)}
            </Text>
          </Card.Content>
        </Card>
        <Card mode="elevated" style={styles.flexCard}>
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("TRAINING TIME")}
            </Text>
            <Text variant="headlineSmall">{formatDuration(summary.totalDurationSeconds)}</Text>
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              Avg RPE · {summary.avgRpe ?? "—"}
            </Text>
          </Card.Content>
        </Card>
      </View>

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <View style={styles.rowBetween}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("PLANNED SESSIONS")}
            </Text>
            <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
              {summary.completedPlannedSessions}/{summary.plannedSessions} sessions
            </Text>
          </View>
          <View style={styles.adherenceRow}>
            <View style={styles.adherenceValue}>
              <Text variant="headlineSmall">
                {consistency === null ? "—" : formatPercent(consistency)}
              </Text>
              <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {tr("Regularity")}
              </Text>
            </View>
            <View style={styles.adherenceValue}>
              <Text variant="headlineSmall">
                {completion === null ? "—" : formatPercent(completion)}
              </Text>
              <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {tr("Distance completed")}
              </Text>
            </View>
            <View style={styles.adherenceValue}>
              <Text variant="headlineSmall">{summary.painReports}</Text>
              <Text variant="labelSmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {tr("Pain reports")}
              </Text>
            </View>
          </View>
          <ProgressBar
            progress={(consistency ?? 0) / 100}
            color={theme.colors.primary}
            style={styles.progressBar}
          />
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {summary.plannedSessions > 0
              ? tr(`${formatDistance(summary.plannedDistanceKm)} was scheduled in this period.`)
              : tr("No planned workouts in this period yet.")}
          </Text>
        </Card.Content>
      </Card>

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            {tr("DISTANCE TREND")}
          </Text>
          <Text variant="titleMedium">{tr("Training volume")}</Text>
          {trends ? (
            <VolumeChart points={trends.points} />
          ) : (
            <ChartState loading={trendsQuery.isPending} error={trendsQuery.error} />
          )}
        </Card.Content>
      </Card>

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            {tr("PACE PROGRESSION")}
          </Text>
          <Text variant="titleMedium">{tr("Average pace per bucket")}</Text>
          {trends ? (
            <PaceChart points={trends.points} />
          ) : (
            <ChartState loading={trendsQuery.isPending} error={trendsQuery.error} />
          )}
        </Card.Content>
      </Card>

      <Card mode="elevated">
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            {tr("PERSONAL RECORDS")}
          </Text>
          {summary.personalRecords.length > 0 ? (
            summary.personalRecords.map((record) => (
              <RecordRow key={record.id} record={record} />
            ))
          ) : (
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              No qualifying personal record yet. Records require a completed distance within 2% of
              the target.
            </Text>
          )}
        </Card.Content>
      </Card>

      {hasRuns ? (
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("COACHING INSIGHTS")}
            </Text>
            {summary.insights.map((insight) => (
              <InsightRow key={insight.code} insight={insight} />
            ))}
          </Card.Content>
        </Card>
      ) : null}

      {summary.recentComparisons.length > 0 ? (
        <Card mode="elevated">
          <Card.Content style={styles.cardContent}>
            <Text variant="labelMedium" style={styles.eyebrow}>
              {tr("RECENT WORKOUT COMPARISON")}
            </Text>
            {summary.recentComparisons.slice(0, 4).map((comparison) => (
              <ComparisonRow key={comparison.completedWorkoutId} comparison={comparison} />
            ))}
          </Card.Content>
        </Card>
      ) : null}

      {!hasRuns ? (
        <Card mode="contained" style={{ borderRadius: radius.md }}>
          <Card.Content style={styles.cardContent}>
            <Text variant="titleMedium">{tr("Your first chart starts with a run")}</Text>
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              {tr("Record a GPS or manual workout, then add feedback. Progress, pace and regularity come from your saved runs.")}
            </Text>
          </Card.Content>
        </Card>
      ) : null}
    </Screen>
  );
}

function HeroMetric({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.heroMetric}>
      <Text variant="titleMedium" style={styles.heroMetricValue}>
        {value}
      </Text>
      <Text variant="labelSmall" style={styles.heroMetricLabel}>
        {label}
      </Text>
    </View>
  );
}

function RecordRow({ record }: { record: PersonalRecord }) {
  const theme = useTheme();
  return (
    <View style={styles.recordRow}>
      <View style={[styles.recordBadge, { backgroundColor: theme.colors.primaryContainer }]}>
        <Ionicons name="trophy-outline" size={18} color={theme.colors.primary} />
      </View>
      <View style={styles.recordBody}>
        <Text variant="titleSmall">{RECORD_LABELS[record.distanceLabel]}</Text>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          {record.achievedOn
            ? tr(`Achieved ${formatShortDate(record.achievedOn)} · ${record.actualDistanceKm?.toFixed(2) ?? "—"} km`)
            : "Baseline record from your runner profile"}
        </Text>
      </View>
      <Text variant="titleMedium">{formatClock(record.timeSeconds)}</Text>
    </View>
  );
}

function InsightRow({ insight }: { insight: PerformanceInsight }) {
  const theme = useTheme();
  const toneColor = toneColors(insight.tone, theme);
  return (
    <View style={[styles.insightRow, { borderLeftColor: toneColor }]}>
      <Text variant="titleSmall">{insight.title}</Text>
      <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
        {insight.message}
      </Text>
    </View>
  );
}

function toneColors(tone: InsightTone, theme: MD3Theme) {
  if (tone === "POSITIVE") {
    return theme.colors.primary;
  }
  if (tone === "WARNING") {
    return theme.colors.secondary;
  }
  return theme.colors.tertiary;
}

function ComparisonRow({ comparison }: { comparison: WorkoutComparison }) {
  const theme = useTheme();
  const faster = comparison.paceDeltaSecPerKm != null && comparison.paceDeltaSecPerKm < 0;
  const paceDelta =
    comparison.paceDeltaSecPerKm == null
      ? null
      : `${comparison.paceDeltaSecPerKm > 0 ? "+" : ""}${comparison.paceDeltaSecPerKm}s/km`;
  const label =
    WORKOUT_LABELS[comparison.workoutType as keyof typeof WORKOUT_LABELS] ??
    comparison.workoutType.replaceAll("_", " ").toLowerCase();
  return (
    <View style={styles.comparisonRow}>
      <View style={styles.comparisonBody}>
        <Text variant="titleSmall">{label}</Text>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          {formatShortDate(comparison.date)} · {formatDistance(comparison.actualDistanceKm)} actual
          {comparison.plannedDistanceKm != null
            ? tr(` / ${formatDistance(comparison.plannedDistanceKm)} planned`)
            : ""}
        </Text>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          {formatPace(comparison.actualPaceSecPerKm)} actual
          {comparison.plannedPaceSecPerKm != null
            ? tr(` · ${formatPace(comparison.plannedPaceSecPerKm)} target`)
            : ""}
        </Text>
      </View>
      {paceDelta ? (
        <View
          style={[
            styles.deltaBadge,
            { backgroundColor: faster ? theme.colors.primaryContainer : theme.colors.surfaceVariant },
          ]}
        >
          <Text variant="labelSmall" style={{ color: faster ? theme.colors.onPrimaryContainer : theme.colors.onSurfaceVariant }}>
            {paceDelta}
          </Text>
        </View>
      ) : null}
    </View>
  );
}

function ChartState({ loading, error }: { loading: boolean; error: unknown }) {
  const theme = useTheme();
  return (
    <Text variant="bodySmall" style={{ color: error ? theme.colors.error : theme.colors.onSurfaceVariant }}>
      {loading ? "Loading chart…" : getErrorMessage(error, "Trend data is unavailable.")}
    </Text>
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
  filterRow: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: spacing.xs,
  },
  hero: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    gap: spacing.sm,
  },
  heroEyebrow: {
    color: "rgba(239, 255, 247, 0.72)",
    letterSpacing: 1.6,
    fontWeight: "700",
  },
  heroValue: {
    color: "#FFFFFF",
    fontWeight: "800",
  },
  heroRow: {
    flexDirection: "row",
    gap: spacing.md,
  },
  heroMetric: {
    flex: 1,
    gap: 1,
  },
  heroMetricValue: {
    color: "#FFFFFF",
    fontWeight: "700",
  },
  heroMetricLabel: {
    color: "rgba(239, 255, 247, 0.7)",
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
  },
  heroBadgeText: {
    color: "#EFFFF7",
    fontWeight: "600",
  },
  heroHint: {
    color: "rgba(239, 255, 247, 0.75)",
  },
  twoColumn: {
    flexDirection: "row",
    gap: spacing.sm,
  },
  flexCard: {
    flex: 1,
    borderRadius: radius.md,
  },
  cardContent: {
    gap: spacing.sm,
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  adherenceRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  adherenceValue: {
    flex: 1,
    gap: 2,
  },
  progressBar: {
    height: 8,
    borderRadius: radius.pill,
  },
  recordRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    paddingVertical: spacing.xs,
  },
  recordBadge: {
    width: 38,
    height: 38,
    borderRadius: 14,
    alignItems: "center",
    justifyContent: "center",
  },
  recordBody: {
    flex: 1,
    gap: 1,
  },
  insightRow: {
    borderLeftWidth: 3,
    paddingLeft: spacing.sm,
    gap: 2,
  },
  comparisonRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    paddingVertical: spacing.xs,
  },
  comparisonBody: {
    flex: 1,
    gap: 1,
  },
  deltaBadge: {
    paddingVertical: 4,
    paddingHorizontal: spacing.sm,
    borderRadius: radius.pill,
  },
});
