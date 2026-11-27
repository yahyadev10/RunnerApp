import {
  haversineMeters,
  isPlausibleCoordinate,
  isUsablePoint,
  paceFromSegment,
  secondsBetween,
} from "@/features/run/geo";
import type { ActiveRun } from "@/features/run/run-storage";
import type { GpsPointPayload } from "@/types/workout";

export interface LocationSample {
  latitude: number;
  longitude: number;
  altitudeM: number | null;
  accuracyM: number | null;
  recordedAt: string;
}

export function applyLocationSample(
  run: ActiveRun,
  sample: LocationSample,
): ActiveRun | null {
  if (run.status !== "running") {
    return null;
  }
  if (!isPlausibleCoordinate(sample.latitude, sample.longitude)) {
    return null;
  }
  const point: GpsPointPayload = {
    latitude: sample.latitude,
    longitude: sample.longitude,
    elevationM: sample.altitudeM,
    accuracyM: sample.accuracyM,
    recordedAt: sample.recordedAt,
  };
  const previous = run.points[run.points.length - 1];
  if (!isUsablePoint(previous, point, point.accuracyM)) {
    return null;
  }

  let incrementKm = 0;
  let segmentPace: number | null = null;
  let elevationGainM = run.elevationGainM;
  if (previous) {
    incrementKm = haversineMeters(previous, point) / 1000;
    segmentPace = paceFromSegment(
      incrementKm * 1000,
      secondsBetween(previous.recordedAt, point.recordedAt),
    );
    if (
      previous.elevationM !== null &&
      point.elevationM !== null &&
      point.elevationM > previous.elevationM
    ) {
      elevationGainM += point.elevationM - previous.elevationM;
    }
  }

  const smoothedPace =
    segmentPace === null
      ? run.currentPaceSecPerKm
      : run.currentPaceSecPerKm === null
        ? segmentPace
        : Math.round(run.currentPaceSecPerKm * 0.6 + segmentPace * 0.4);

  return {
    ...run,
    points: [...run.points, point],
    distanceKm: run.distanceKm + incrementKm,
    elevationGainM,
    currentPaceSecPerKm:
      smoothedPace !== null && smoothedPace >= 120 && smoothedPace <= 1200
        ? smoothedPace
        : run.currentPaceSecPerKm,
  };
}
