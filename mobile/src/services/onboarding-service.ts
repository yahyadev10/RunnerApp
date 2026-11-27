import type {
  DayOfWeek,
  OnboardingData,
  OnboardingStatusResponse,
  PreferredLanguage,
} from "@/types/onboarding";

import { api } from "./api";

export const onboardingService = {
  async status(): Promise<OnboardingStatusResponse> {
    const { data } = await api.get<OnboardingStatusResponse>("/onboarding/status");
    return { completed: data.completed, completedAt: data.completedAt ?? null, data: data.data ?? null };
  },

  async saveDraft(payload: OnboardingData): Promise<OnboardingStatusResponse> {
    const { data } = await api.put<OnboardingStatusResponse>("/onboarding/draft", payload);
    return { completed: data.completed, completedAt: data.completedAt ?? null, data: data.data ?? null };
  },

  async complete(payload: OnboardingData): Promise<OnboardingStatusResponse> {
    const { data } = await api.post<OnboardingStatusResponse>("/onboarding/complete", payload);
    return { completed: data.completed, completedAt: data.completedAt ?? null, data: data.data ?? null };
  },
};

export function detectLanguage(): PreferredLanguage {
  try {
    const locale = Intl.DateTimeFormat().resolvedOptions().locale;
    return locale.toLowerCase().startsWith("fr") ? "fr" : "en";
  } catch {
    return "en";
  }
}

export function detectTimeZone(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC";
  } catch {
    return "UTC";
  }
}

export function createEmptyOnboardingData(
  fullName = "",
  language: PreferredLanguage = detectLanguage(),
  timeZone: string = detectTimeZone(),
): OnboardingData {
  return {
    fullName,
    age: null,
    weightKg: null,
    heightCm: null,
    preferredLanguage: language,
    timeZone,
    experienceLevel: null,
    experienceMonths: null,
    weeklyFrequency: null,
    avgWeeklyDistanceKm: null,
    comfortableDistanceKm: null,
    objectives: [],
    targetRaceDate: null,
    targetTimeSeconds: null,
    trainingDaysPerWeek: null,
    preferredTrainingDays: [],
    restDays: [],
    maxSessionMinutes: null,
    fatigueLevel: null,
    recoveryStatus: null,
    injuries: null,
    currentPain: null,
    sleepHours: null,
    personalRecords: [],
  };
}

export function mergeOnboardingData(
  base: OnboardingData,
  incoming: OnboardingData | null | undefined,
): OnboardingData {
  if (!incoming) {
    return base;
  }
  return {
    ...base,
    ...incoming,
    fullName: incoming.fullName?.trim() ? incoming.fullName : base.fullName,
    preferredLanguage: incoming.preferredLanguage ?? base.preferredLanguage,
    timeZone: incoming.timeZone ?? base.timeZone,
    objectives: incoming.objectives ?? [],
    preferredTrainingDays: incoming.preferredTrainingDays ?? [],
    restDays: incoming.restDays ?? [],
    personalRecords: incoming.personalRecords ?? [],
  };
}

export const ORDERED_DAYS: DayOfWeek[] = [
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
  "SUNDAY",
];
