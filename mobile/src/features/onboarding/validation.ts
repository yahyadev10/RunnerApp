import type { DayOfWeek } from "@/types/onboarding";

export function toInteger(value: string): number | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return null;
  }
  const parsed = Number.parseInt(trimmed.replace(/[^0-9-]/g, ""), 10);
  return Number.isNaN(parsed) ? null : parsed;
}

export function toDecimal(value: string): number | null {
  const trimmed = value.trim().replace(",", ".");
  if (!trimmed) {
    return null;
  }
  const parsed = Number.parseFloat(trimmed.replace(/[^0-9.-]/g, ""));
  return Number.isNaN(parsed) ? null : parsed;
}

export function isValidTimeZone(value: string): boolean {
  if (!value.trim()) {
    return false;
  }
  try {
    new Intl.DateTimeFormat(undefined, { timeZone: value.trim() });
    return true;
  } catch {
    return false;
  }
}

export function isFutureDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return false;
  }
  const date = new Date(`${value}T00:00:00`);
  if (Number.isNaN(date.getTime())) {
    return false;
  }
  return value > new Date().toISOString().slice(0, 10);
}

export function parseDuration(value: string): number | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return null;
  }
  const parts = trimmed.split(":");
  if (parts.length === 0 || parts.length > 3) {
    return null;
  }
  if (parts.some((part) => part === "" || !/^\d+$/.test(part))) {
    return null;
  }
  const numbers = parts.map((part) => Number.parseInt(part, 10));
  let hours = 0;
  let minutes = 0;
  let seconds = 0;
  if (numbers.length === 3) {
    [hours, minutes, seconds] = numbers as [number, number, number];
  } else if (numbers.length === 2) {
    [minutes, seconds] = numbers as [number, number];
  } else {
    [minutes] = numbers as [number];
  }
  if (minutes > 59 || seconds > 59) {
    return null;
  }
  return hours * 3600 + minutes * 60 + seconds;
}

export function formatDuration(seconds: number | null): string {
  if (seconds === null || seconds <= 0) {
    return "";
  }
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  const remaining = seconds % 60;
  const paddedMinutes = String(minutes).padStart(2, "0");
  const paddedSeconds = String(remaining).padStart(2, "0");
  return hours > 0 ? `${hours}:${paddedMinutes}:${paddedSeconds}` : `${minutes}:${paddedSeconds}`;
}

export function restDaysFrom(preferred: DayOfWeek[], allDays: DayOfWeek[]): DayOfWeek[] {
  return allDays.filter((day) => !preferred.includes(day));
}

export function toggleItem<T>(items: T[], value: T): T[] {
  return items.includes(value) ? items.filter((item) => item !== value) : [...items, value];
}
