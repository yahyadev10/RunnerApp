import AsyncStorage from "@react-native-async-storage/async-storage";
import { create } from "zustand";

export type Language = "en" | "fr";

const LANGUAGE_KEY = "pacepilot.language";

function detectLanguage(): Language {
  try {
    const locale = Intl.DateTimeFormat().resolvedOptions().locale || "en";
    return locale.toLowerCase().startsWith("fr") ? "fr" : "en";
  } catch {
    return "en";
  }
}

interface LanguageState {
  language: Language;
  hydrated: boolean;
  hydrate: () => Promise<void>;
  setLanguage: (language: Language, persist?: boolean) => Promise<void>;
}

export const useLanguageStore = create<LanguageState>((set) => ({
  language: detectLanguage(),
  hydrated: false,

  async hydrate() {
    try {
      const stored = await AsyncStorage.getItem(LANGUAGE_KEY);
      set({
        language: stored === "fr" || stored === "en" ? stored : detectLanguage(),
        hydrated: true,
      });
    } catch {
      set({ hydrated: true });
    }
  },

  async setLanguage(language, persist = true) {
    set({ language });
    if (persist) {
      try {
        await AsyncStorage.setItem(LANGUAGE_KEY, language);
      } catch {
        set({ language });
      }
    }
  },
}));
