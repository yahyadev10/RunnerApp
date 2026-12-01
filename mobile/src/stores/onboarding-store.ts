import { tr } from "@/i18n";
import { create } from "zustand";

import {
  createEmptyOnboardingData,
  mergeOnboardingData,
  onboardingService,
} from "@/services/onboarding-service";
import { getErrorMessage } from "@/services/http-error";
import type { AuthUser } from "@/types/auth";
import type { OnboardingData, OnboardingStatusResponse } from "@/types/onboarding";

export type OnboardingLoadStatus = "unknown" | "loading" | "incomplete" | "complete";

interface OnboardingState {
  status: OnboardingLoadStatus;
  completedAt: string | null;
  data: OnboardingData;
  saving: boolean;
  completing: boolean;
  error: string | null;
  load: (user: AuthUser) => Promise<void>;
  update: (patch: Partial<OnboardingData>) => void;
  saveDraft: () => Promise<void>;
  complete: () => Promise<void>;
  reset: () => void;
}

function applyStatus(response: OnboardingStatusResponse, current: OnboardingData): Partial<OnboardingState> {
  return {
    status: response.completed ? "complete" : "incomplete",
    completedAt: response.completedAt,
    data: mergeOnboardingData(current, response.data),
  };
}

export const useOnboardingStore = create<OnboardingState>((set, get) => ({
  status: "unknown",
  completedAt: null,
  data: createEmptyOnboardingData(),
  saving: false,
  completing: false,
  error: null,

  async load(user) {
    set({ status: "loading", error: null });
    const base = createEmptyOnboardingData(user.fullName);
    try {
      const response = await onboardingService.status();
      set({
        status: response.completed ? "complete" : "incomplete",
        completedAt: response.completedAt,
        data: mergeOnboardingData(base, response.data),
      });
    } catch (error) {
      set({
        status: "incomplete",
        data: base,
        error: getErrorMessage(error, tr("Unable to load your runner profile.")),
      });
    }
  },

  update(patch) {
    set((state) => ({ data: { ...state.data, ...patch }, error: null }));
  },

  async saveDraft() {
    set({ saving: true, error: null });
    try {
      const response = await onboardingService.saveDraft(get().data);
      set({ ...applyStatus(response, get().data), saving: false });
    } catch (error) {
      set({ saving: false, error: getErrorMessage(error, tr("Unable to save your progress.")) });
      throw error;
    }
  },

  async complete() {
    set({ completing: true, error: null });
    try {
      const response = await onboardingService.complete(get().data);
      set({ ...applyStatus(response, get().data), completing: false });
    } catch (error) {
      set({ completing: false, error: getErrorMessage(error, tr("Unable to complete onboarding.")) });
      throw error;
    }
  },

  reset() {
    set({
      status: "unknown",
      completedAt: null,
      data: createEmptyOnboardingData(),
      saving: false,
      completing: false,
      error: null,
    });
  },
}));
