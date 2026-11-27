export interface Coordinate {
  latitude: number;
  longitude: number;
}

const EARTH_RADIUS_M = 6371000;

function toRadians(value: number): number {
  return (value * Math.PI) / 180;
}

export function haversineMeters(from: Coordinate, to: Coordinate): number {
  const deltaLat = toRadians(to.latitude - from.latitude);
  const deltaLon = toRadians(to.longitude - from.longitude);
  const lat1 = toRadians(from.latitude);
  const lat2 = toRadians(to.latitude);
  const a =
    Math.sin(deltaLat / 2) ** 2 +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(deltaLon / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
}

export function secondsBetween(fromIso: string, toIso: string): number {
  return Math.max(0, (new Date(toIso).getTime() - new Date(fromIso).getTime()) / 1000);
}

export function paceFromSegment(
  distanceMeters: number,
  elapsedSeconds: number,
): number | null {
  if (distanceMeters < 3 || elapsedSeconds <= 0) {
    return null;
  }
  return Math.round((elapsedSeconds / distanceMeters) * 1000);
}

export function isUsablePoint(
  previous: { latitude: number; longitude: number; recordedAt: string } | undefined,
  next: { latitude: number; longitude: number; recordedAt: string },
  accuracyM: number | null,
): boolean {
  if (accuracyM !== null && accuracyM > 60) {
    return false;
  }
  if (!previous) {
    return true;
  }
  const distance = haversineMeters(previous, next);
  const seconds = secondsBetween(previous.recordedAt, next.recordedAt);
  if (distance < 2.5) {
    return false;
  }
  if (seconds <= 2 && distance > 60) {
    return false;
  }
  if (seconds <= 10 && distance > 250) {
    return false;
  }
  return true;
}

export function isPlausibleCoordinate(latitude: number, longitude: number): boolean {
  return (
    Number.isFinite(latitude) &&
    Number.isFinite(longitude) &&
    latitude >= -90 &&
    latitude <= 90 &&
    longitude >= -180 &&
    longitude <= 180 &&
    !(latitude === 0 && longitude === 0)
  );
}

export function encodePolyline(points: Coordinate[]): string | null {
  if (points.length < 2) {
    return null;
  }
  let lastLat = 0;
  let lastLon = 0;
  let encoded = "";
  for (const point of points) {
    const lat = Math.round(point.latitude * 1e5);
    const lon = Math.round(point.longitude * 1e5);
    encoded += encodeValue(lat - lastLat);
    encoded += encodeValue(lon - lastLon);
    lastLat = lat;
    lastLon = lon;
  }
  return encoded;
}

function encodeValue(value: number): string {
  let remaining = value < 0 ? ~(value << 1) : value << 1;
  let output = "";
  while (remaining >= 0x20) {
    output += String.fromCharCode((0x20 | (remaining & 0x1f)) + 63);
    remaining >>= 5;
  }
  output += String.fromCharCode(remaining + 63);
  return output;
}

export function createClientId(): string {
  const hex = "0123456789abcdef";
  let value = "";
  for (let index = 0; index < 36; index += 1) {
    if (index === 8 || index === 13 || index === 18 || index === 23) {
      value += "-";
    } else if (index === 14) {
      value += "4";
    } else if (index === 19) {
      const variant = 8 + Math.floor(Math.random() * 4);
      value += hex[variant];
    } else {
      value += hex[Math.floor(Math.random() * 16)];
    }
  }
  return value;
}
