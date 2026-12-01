import { tr } from "@/i18n";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import { HelperText, Text, TextInput, useTheme } from "react-native-paper";

import { ChoiceChips } from "@/features/onboarding/ChoiceChips";
import { RECOVERY_OPTIONS } from "@/features/onboarding/catalog";
import { OnboardingShell } from "@/features/onboarding/OnboardingShell";
import { OptionCard } from "@/features/onboarding/OptionCard";
import { toDecimal } from "@/features/onboarding/validation";
import { useAuthStore } from "@/stores/auth-store";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { radius, spacing } from "@/theme";
import type { RecoveryStatus } from "@/types/onboarding";

const FATIGUE_OPTIONS = Array.from({ length: 10 }, (_, index) => ({
  value: String(index + 1),
  label: String(index + 1),
}));

interface Errors {
  fatigue?: string;
  recovery?: string;
  sleep?: string;
}

export default function AssessmentScreen() {
  const theme = useTheme();
  const router = useRouter();
  const data = useOnboardingStore((state) => state.data);
  const update = useOnboardingStore((state) => state.update);
  const complete = useOnboardingStore((state) => state.complete);
  const completing = useOnboardingStore((state) => state.completing);
  const storeError = useOnboardingStore((state) => state.error);
  const refreshUser = useAuthStore((state) => state.refreshUser);
  const [errors, setErrors] = useState<Errors>({});

  function validate(): boolean {
    const next: Errors = {};
    if (
      data.fatigueLevel === null ||
      data.fatigueLevel < 1 ||
      data.fatigueLevel > 10
    ) {
      next.fatigue = "Select your current fatigue level.";
    }
    if (!data.recoveryStatus) {
      next.recovery = "Select your recovery status.";
    }
    if (data.sleepHours !== null && (data.sleepHours < 0 || data.sleepHours > 24)) {
      next.sleep = "Sleep must be between 0 and 24 hours.";
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  }

  async function onFinish() {
    if (!validate()) {
      return;
    }
    update({
      injuries: data.injuries?.trim() || null,
      currentPain: data.currentPain?.trim() || null,
    });
    try {
      await complete();
      await refreshUser().catch(() => undefined);
      router.replace("/");
    } catch {
      // The store exposes the error to the shell.
    }
  }

  function goBack() {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/availability");
    }
  }

  return (
    <OnboardingShell
      step={5}
      title={tr("How do you feel right now?")}
      subtitle={tr("Honest recovery data keeps your first weeks safe and realistic. You can update this after every run.")}
      onBack={goBack}
      onNext={() => void onFinish()}
      nextLabel={tr("Create my profile")}
      nextLoading={completing}
      error={storeError}
    >
      <View style={styles.section}>
        <Text variant="titleSmall">{tr("Current fatigue (1 = fresh, 10 = exhausted)")}</Text>
        <ChoiceChips<string>
          options={FATIGUE_OPTIONS}
          selected={data.fatigueLevel === null ? [] : [String(data.fatigueLevel)]}
          onToggle={(value) => update({ fatigueLevel: Number(value) })}
        />
        {errors.fatigue ? <HelperText type="error">{errors.fatigue}</HelperText> : null}
      </View>

      <View style={styles.section}>
        <Text variant="titleSmall">{tr("Recovery status")}</Text>
        <View style={styles.list}>
          {RECOVERY_OPTIONS.map((option) => (
            <OptionCard
              key={option.value}
              label={option.label}
              description={option.description}
              icon={option.icon}
              selected={data.recoveryStatus === option.value}
              onPress={() => update({ recoveryStatus: option.value as RecoveryStatus })}
            />
          ))}
        </View>
        {errors.recovery ? <HelperText type="error">{errors.recovery}</HelperText> : null}
      </View>

      <TextInput
        label={tr("Previous injuries (optional)")}
        mode="outlined"
        value={data.injuries ?? ""}
        onChangeText={(value) => update({ injuries: value })}
        multiline
        numberOfLines={3}
        maxLength={2000}
        style={{ backgroundColor: theme.colors.surface }}
      />

      <TextInput
        label={tr("Current pain or discomfort (optional)")}
        mode="outlined"
        value={data.currentPain ?? ""}
        onChangeText={(value) => update({ currentPain: value })}
        multiline
        numberOfLines={3}
        maxLength={2000}
        style={{ backgroundColor: theme.colors.surface }}
      />

      <TextInput
        label={tr("Average sleep (hours, optional)")}
        mode="outlined"
        value={data.sleepHours === null ? "" : String(data.sleepHours)}
        onChangeText={(value) => update({ sleepHours: toDecimal(value) })}
        keyboardType="decimal-pad"
        error={Boolean(errors.sleep)}
        left={<TextInput.Icon icon="moon-waning-crescent" />}
        style={{ backgroundColor: theme.colors.surface }}
      />
      {errors.sleep ? <HelperText type="error">{errors.sleep}</HelperText> : null}

      <View style={[styles.disclaimer, { backgroundColor: theme.colors.surfaceVariant }]}>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          PacePilot does not diagnose medical conditions. If pain persists or worsens, stop
          training and consult a qualified professional.
        </Text>
      </View>
    </OnboardingShell>
  );
}

const styles = StyleSheet.create({
  section: {
    gap: spacing.sm,
  },
  list: {
    gap: spacing.sm,
  },
  disclaimer: {
    padding: spacing.md,
    borderRadius: radius.md,
  },
});
