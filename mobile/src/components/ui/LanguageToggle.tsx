import { Platform } from "react-native";
import { SegmentedButtons } from "react-native-paper";

import { useLanguageStore, type Language } from "@/stores/language-store";

interface LanguageToggleProps {
  onValueChange?: (language: Language) => void | Promise<void>;
}

export function LanguageToggle({ onValueChange }: LanguageToggleProps) {
  const language = useLanguageStore((state) => state.language);
  const setLanguage = useLanguageStore((state) => state.setLanguage);

  async function onChange(value: string) {
    const next = value as Language;
    await setLanguage(next);
    if (onValueChange) {
      await onValueChange(next);
      return;
    }
    if (Platform.OS === "web" && typeof window !== "undefined") {
      window.location.reload();
    }
  }

  return (
    <SegmentedButtons
      value={language}
      onValueChange={(value) => void onChange(value)}
      buttons={[
        { value: "en", label: "EN", icon: "translate" },
        { value: "fr", label: "FR", icon: "translate" },
      ]}
    />
  );
}
