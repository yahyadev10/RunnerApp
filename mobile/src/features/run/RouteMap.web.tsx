import { StyleSheet, View } from "react-native";
import { Text, useTheme } from "react-native-paper";

import { radius, spacing } from "@/theme";
import type { GpsPointPayload } from "@/types/workout";

interface RouteMapProps {
  points: GpsPointPayload[];
  height?: number;
}

export function RouteMap({ points, height = 220 }: RouteMapProps) {
  const theme = useTheme();

  if (points.length < 2) {
    return (
      <View
        style={[
          styles.empty,
          { height, backgroundColor: theme.colors.surfaceVariant, borderRadius: radius.md },
        ]}
      >
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          The route appears after the first GPS points are recorded.
        </Text>
      </View>
    );
  }

  const latitudes = points.map((point) => point.latitude);
  const longitudes = points.map((point) => point.longitude);
  const minLat = Math.min(...latitudes);
  const maxLat = Math.max(...latitudes);
  const minLon = Math.min(...longitudes);
  const maxLon = Math.max(...longitudes);
  const latSpan = maxLat - minLat || 0.001;
  const lonSpan = maxLon - minLon || 0.001;
  const step = Math.max(1, Math.ceil(points.length / 80));

  return (
    <View
      style={[
        styles.frame,
        { height, backgroundColor: theme.colors.surfaceVariant, borderRadius: radius.md },
      ]}
    >
      <View style={[styles.gridLine, styles.gridVertical]} />
      <View style={[styles.gridLine, styles.gridHorizontal]} />
      {points
        .filter((_, index) => index % step === 0)
        .map((point, index) => {
          const left = 8 + ((point.longitude - minLon) / lonSpan) * 84;
          const top = 92 - ((point.latitude - minLat) / latSpan) * 84;
          return (
            <View
              key={`${point.recordedAt}-${index}`}
              style={[
                styles.dot,
                {
                  left: `${left}%`,
                  top: `${top}%`,
                  backgroundColor: theme.colors.primary,
                },
              ]}
            />
          );
        })}
      <View
        style={[
          styles.start,
          {
            left: `${8 + ((points[0]!.longitude - minLon) / lonSpan) * 84}%`,
            top: `${92 - ((points[0]!.latitude - minLat) / latSpan) * 84}%`,
            backgroundColor: theme.colors.primary,
          },
        ]}
      />
      <View
        style={[
          styles.finish,
          {
            left: `${8 + ((points[points.length - 1]!.longitude - minLon) / lonSpan) * 84}%`,
            top: `${92 - ((points[points.length - 1]!.latitude - minLat) / latSpan) * 84}%`,
            backgroundColor: theme.colors.secondary,
          },
        ]}
      />
      <Text
        variant="labelSmall"
        style={[styles.caption, { color: theme.colors.onSurfaceVariant }]}
      >
        Route preview · open on iOS/Android for the full map
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  frame: {
    position: "relative",
    overflow: "hidden",
    width: "100%",
  },
  empty: {
    alignItems: "center",
    justifyContent: "center",
    padding: spacing.lg,
  },
  gridLine: {
    position: "absolute",
    backgroundColor: "rgba(14, 159, 110, 0.12)",
  },
  gridVertical: {
    left: "50%",
    top: 0,
    bottom: 0,
    width: 1,
  },
  gridHorizontal: {
    top: "50%",
    left: 0,
    right: 0,
    height: 1,
  },
  dot: {
    position: "absolute",
    width: 4,
    height: 4,
    borderRadius: 2,
    marginLeft: -2,
    marginTop: -2,
  },
  start: {
    position: "absolute",
    width: 12,
    height: 12,
    borderRadius: 6,
    marginLeft: -6,
    marginTop: -6,
    borderWidth: 2,
    borderColor: "#FFFFFF",
  },
  finish: {
    position: "absolute",
    width: 12,
    height: 12,
    borderRadius: 3,
    marginLeft: -6,
    marginTop: -6,
    borderWidth: 2,
    borderColor: "#FFFFFF",
  },
  caption: {
    position: "absolute",
    left: spacing.sm,
    bottom: spacing.sm,
  },
});
