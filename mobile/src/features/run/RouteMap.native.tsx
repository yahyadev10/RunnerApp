import { StyleSheet, View } from "react-native";
import MapView, { Marker, Polyline } from "react-native-maps";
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

  const coordinates = points.map((point) => ({
    latitude: point.latitude,
    longitude: point.longitude,
  }));
  const latitudes = coordinates.map((point) => point.latitude);
  const longitudes = coordinates.map((point) => point.longitude);
  const minLat = Math.min(...latitudes);
  const maxLat = Math.max(...latitudes);
  const minLon = Math.min(...longitudes);
  const maxLon = Math.max(...longitudes);

  return (
    <View style={[styles.frame, { height, borderRadius: radius.md }]}>
      <MapView
        style={StyleSheet.absoluteFill}
        initialRegion={{
          latitude: (minLat + maxLat) / 2,
          longitude: (minLon + maxLon) / 2,
          latitudeDelta: Math.max(0.002, (maxLat - minLat) * 1.6),
          longitudeDelta: Math.max(0.002, (maxLon - minLon) * 1.6),
        }}
        scrollEnabled={false}
        zoomEnabled={false}
        pitchEnabled={false}
        rotateEnabled={false}
      >
        <Polyline coordinates={coordinates} strokeColor={theme.colors.primary} strokeWidth={4} />
        <Marker coordinate={coordinates[0]!} title="Start" pinColor={theme.colors.primary} />
        <Marker
          coordinate={coordinates[coordinates.length - 1]!}
          title="Finish"
          pinColor={theme.colors.secondary}
        />
      </MapView>
    </View>
  );
}

const styles = StyleSheet.create({
  frame: {
    overflow: "hidden",
    width: "100%",
  },
  empty: {
    alignItems: "center",
    justifyContent: "center",
    padding: spacing.lg,
  },
});
