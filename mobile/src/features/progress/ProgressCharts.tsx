import { useWindowDimensions, View } from "react-native";
import { Text, useTheme } from "react-native-paper";
import Svg, {
  Circle,
  Line,
  Path,
  Rect,
  Text as SvgText,
} from "react-native-svg";

import { spacing } from "@/theme";
import type { TrendPoint } from "@/types/performance";
import { formatDayMonth, formatPace } from "@/utils/format";

interface ChartProps {
  points: TrendPoint[];
}

const CHART_HEIGHT = 168;
const PADDING_LEFT = 36;
const PADDING_RIGHT = 8;
const PADDING_TOP = 16;
const PADDING_BOTTOM = 26;

function useChartWidth() {
  const { width } = useWindowDimensions();
  return Math.max(240, Math.min(width - 88, 560));
}

function labelIndexes(count: number) {
  if (count <= 5) {
    return new Set(Array.from({ length: count }, (_, index) => index));
  }
  const step = Math.ceil(count / 4);
  const indexes = new Set<number>();
  for (let index = count - 1; index >= 0; index -= step) {
    indexes.add(index);
  }
  indexes.add(0);
  return indexes;
}

export function VolumeChart({ points }: ChartProps) {
  const theme = useTheme();
  const width = useChartWidth();
  const height = CHART_HEIGHT;
  const plotWidth = width - PADDING_LEFT - PADDING_RIGHT;
  const plotHeight = height - PADDING_TOP - PADDING_BOTTOM;
  const maxDistance = Math.max(1, ...points.map((point) => point.distanceKm));
  const slotWidth = plotWidth / Math.max(1, points.length);
  const barWidth = Math.max(4, slotWidth * 0.56);
  const labels = labelIndexes(points.length);
  const axisColor = theme.colors.outlineVariant;
  const labelColor = theme.colors.onSurfaceVariant;

  return (
    <View>
      <Svg width={width} height={height}>
        {[0, 0.5, 1].map((ratio) => {
          const y = PADDING_TOP + plotHeight - plotHeight * ratio;
          return (
            <Line
              key={ratio}
              x1={PADDING_LEFT}
              y1={y}
              x2={width - PADDING_RIGHT}
              y2={y}
              stroke={axisColor}
              strokeWidth={1}
            />
          );
        })}
        <SvgText
          x={PADDING_LEFT - 6}
          y={PADDING_TOP + 4}
          fill={labelColor}
          fontSize={9}
          textAnchor="end"
        >
          {`${maxDistance.toFixed(0)} km`}
        </SvgText>
        <SvgText
          x={PADDING_LEFT - 6}
          y={PADDING_TOP + plotHeight + 3}
          fill={labelColor}
          fontSize={9}
          textAnchor="end"
        >
          0
        </SvgText>
        {points.map((point, index) => {
          const barHeight = Math.max(
            0,
            (point.distanceKm / maxDistance) * plotHeight,
          );
          const x = PADDING_LEFT + index * slotWidth + (slotWidth - barWidth) / 2;
          const y = PADDING_TOP + plotHeight - barHeight;
          return (
            <Rect
              key={`${point.periodStart}-${index}`}
              x={x}
              y={y}
              width={barWidth}
              height={barHeight}
              rx={3}
              fill={point.runCount > 0 ? theme.colors.primary : theme.colors.surfaceVariant}
              opacity={point.runCount > 0 ? 0.9 : 0.7}
            />
          );
        })}
        {points.map((point, index) =>
          labels.has(index) ? (
            <SvgText
              key={`label-${point.periodStart}`}
              x={PADDING_LEFT + index * slotWidth + slotWidth / 2}
              y={height - 8}
              fill={labelColor}
              fontSize={9}
              textAnchor="middle"
            >
              {formatDayMonth(point.periodStart)}
            </SvgText>
          ) : null,
        )}
      </Svg>
    </View>
  );
}

export function PaceChart({ points }: ChartProps) {
  const theme = useTheme();
  const width = useChartWidth();
  const height = CHART_HEIGHT;
  const plotWidth = width - PADDING_LEFT - PADDING_RIGHT;
  const plotHeight = height - PADDING_TOP - PADDING_BOTTOM;
  const paceValues = points
    .map((point) => point.avgPaceSecPerKm)
    .filter((value): value is number => value != null && Number.isFinite(value));
  const labels = labelIndexes(points.length);
  const axisColor = theme.colors.outlineVariant;
  const labelColor = theme.colors.onSurfaceVariant;

  if (paceValues.length === 0) {
    return (
      <View style={{ minHeight: height, justifyContent: "center" }}>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          No completed run with a recorded pace in this period.
        </Text>
      </View>
    );
  }

  const fastest = Math.min(...paceValues);
  const slowest = Math.max(...paceValues);
  const spread = Math.max(20, slowest - fastest);
  const minPace = Math.max(1, fastest - spread * 0.15);
  const maxPace = slowest + spread * 0.15;
  const slotWidth = plotWidth / Math.max(1, points.length);
  const xFor = (index: number) => PADDING_LEFT + index * slotWidth + slotWidth / 2;
  const yFor = (pace: number) =>
    PADDING_TOP + ((pace - minPace) / (maxPace - minPace)) * plotHeight;

  let segment = "";
  const segments: string[] = [];
  points.forEach((point, index) => {
    if (point.avgPaceSecPerKm == null) {
      if (segment) {
        segments.push(segment);
        segment = "";
      }
      return;
    }
    const command = `${xFor(index)} ${yFor(point.avgPaceSecPerKm)}`;
    segment += segment ? ` L ${command}` : `M ${command}`;
  });
  if (segment) {
    segments.push(segment);
  }

  return (
    <View>
      <Svg width={width} height={height}>
        {[0, 0.5, 1].map((ratio) => {
          const y = PADDING_TOP + plotHeight * ratio;
          return (
            <Line
              key={ratio}
              x1={PADDING_LEFT}
              y1={y}
              x2={width - PADDING_RIGHT}
              y2={y}
              stroke={axisColor}
              strokeWidth={1}
            />
          );
        })}
        <SvgText
          x={PADDING_LEFT - 6}
          y={PADDING_TOP + 4}
          fill={labelColor}
          fontSize={9}
          textAnchor="end"
        >
          {formatPace(fastest).replace(" /km", "")}
        </SvgText>
        <SvgText
          x={PADDING_LEFT - 6}
          y={PADDING_TOP + plotHeight + 3}
          fill={labelColor}
          fontSize={9}
          textAnchor="end"
        >
          {formatPace(slowest).replace(" /km", "")}
        </SvgText>
        {segments.map((path, index) => (
          <Path
            key={`segment-${index}`}
            d={path}
            stroke={theme.colors.primary}
            strokeWidth={2.5}
            fill="none"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        ))}
        {points.map((point, index) =>
          point.avgPaceSecPerKm == null ? null : (
            <Circle
              key={`point-${point.periodStart}`}
              cx={xFor(index)}
              cy={yFor(point.avgPaceSecPerKm)}
              r={3.5}
              fill={theme.colors.primary}
            />
          ),
        )}
        {points.map((point, index) =>
          labels.has(index) ? (
            <SvgText
              key={`label-${point.periodStart}`}
              x={xFor(index)}
              y={height - 8}
              fill={labelColor}
              fontSize={9}
              textAnchor="middle"
            >
              {formatDayMonth(point.periodStart)}
            </SvgText>
          ) : null,
        )}
      </Svg>
      <Text
        variant="labelSmall"
        style={{ color: theme.colors.onSurfaceVariant, marginTop: spacing.xs }}
      >
        Lower is faster · buckets without runs are left blank
      </Text>
    </View>
  );
}
