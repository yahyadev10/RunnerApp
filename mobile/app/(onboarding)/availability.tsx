import { tr } from "@/i18n";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import { HelperText, Text, TextInput, useTheme } from "react-native-paper";

import { ChoiceChips } from "@/features/onboarding/ChoiceChips";
import { DAY_OPTIONS } from "@/features/onboarding/catalog";
import { OnboardingShell } from "@/features/onboarding/OnboardingShell";
import {
  restDaysFrom,
  toggleItem,
  toInteger,
} from "@/features/onboarding/validation";
import { ORDERED_DAYS } from "@/services/onboarding-service";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { radius, spacing } from "@/theme";
import type { DayOfWeek } from "@/types/onboarding";

const DAY_COUNT_OPTIONS = ["1", "2", "3", "4", "5", "6", "7"].map((value) => ({
  value,
  label: value,
}));

interface Errors {
  days?: string;
  preferredDays?: string;
  maxSession?: string;
}

export default function AvailabilityScreen() {
  const theme = useTheme();
  const router = useRouter();
  const data = useOnboardingStore((state) => state.data);
  const update = useOnboardingStore((state) => state.update);
  const saveDraft = useOnboardingStore((state) => state.saveDraft);
  const saving = useOnboardingStore((state) => state.saving);
  const storeError = useOnboardingStore((state) => state.error);
  const [errors, setErrors] = useState<Errors>({});
  const [loading, setLoading] = useState(false);

  function setDayCount(value: string) {
    const count = toInteger(value);
    update({ trainingDaysPerWeek: count, restDays: restDaysFrom(data.preferredTrainingDays, ORDERED_DAYS) });
    setErrors((current) => ({ ...current, days: undefined, preferredDays: undefined }));
  }

  function toggleDay(day: DayOfWeek) {
    const next = toggleItem(data.preferredTrainingDays, day).sort(
      (left, right) => ORDERED_DAYS.indexOf(left) - ORDERED_DAYS.indexOf(right),
    );
    update({ preferredTrainingDays: next, restDays: restDaysFrom(next, ORDERED_DAYS) });
    setErrors((current) => ({ ...current, preferredDays: undefined }));
  }

  function validate(): boolean {
    const next: Errors = {};
    if (data.trainingDaysPerWeek === null) {
      next.days = "Choose how many days you can train.";
    }
    if (data.preferredTrainingDays.length === 0) {
      next.preferredDays = "Select at least one training day.";
    } else if (
      data.trainingDaysPerWeek !== null &&
      data.preferredTrainingDays.length !== data.trainingDaysPerWeek
    ) {
      next.preferredDays = tr(`Select exactly ${data.trainingDaysPerWeek} day${
        data.trainingDaysPerWeek === 1 ? "" : "s"
      }, or change the weekly number.`);
    }
    if (
      data.maxSessionMinutes === null ||
      data.maxSessionMinutes < 10 ||
      data.maxSessionMinutes > 360
    ) {
      next.maxSession = "Enter a duration between 10 and 360 minutes.";
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  }

  async function onNext() {
    if (!validate()) {
      return;
    }
    setLoading(true);
    try {
      await saveDraft();
      router.push("/assessment");
    } catch {
      // The store exposes the error to the shell.
    } finally {
      setLoading(false);
    }
  }

  function goBack() {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/experience");
    }
  }

  const restLabel =
    data.restDays.length === 0
      ? tr("No rest day selected.")
      : tr(`Rest days: ${DAY_OPTIONS.filter((day) => data.restDays.includes(day.value))
          .map((day) => day.label)
          .join(", ")}`);

  return (
    <OnboardingShell
      step={4}
      title={tr("When can you train?")}
      subtitle={tr("Your plan will only schedule sessions you can realistically complete. Rest days are the remaining weekdays.")}
      onBack={goBack}
      onNext={() => void onNext()}
      nextLoading={loading || saving}
      error={storeError}
    >
      <View style={styles.section}>
        <Text variant="titleSmall">{tr("Training days per week")}</Text>
        <ChoiceChips<string>
          options={DAY_COUNT_OPTIONS}
          selected={data.trainingDaysPerWeek === null ? [] : [String(data.trainingDaysPerWeek)]}
          onToggle={setDayCount}
        />
        {errors.days ? <HelperText type="error">{errors.days}</HelperText> : null}
      </View>

      <View style={styles.section}>
        <Text variant="titleSmall">{tr("Preferred training days")}</Text>
        <ChoiceChips<DayOfWeek>
          options={DAY_OPTIONS}
          selected={data.preferredTrainingDays}
          onToggle={toggleDay}
        />
        {errors.preferredDays ? (
          <HelperText type="error">{errors.preferredDays}</HelperText>
        ) : null}
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          {restLabel}
        </Text>
      </View>

      <View style={styles.section}>
        <TextInput
          label={tr("Maximum session duration (minutes)")}
          mode="outlined"
          value={
            data.maxSessionMinutes === null ? "" : String(data.maxSessionMinutes)
          }
          onChangeText={(value) => update({ maxSessionMinutes: toInteger(value) })}
          keyboardType="number-pad"
          error={Boolean(errors.maxSession)}
          left={<TextInput.Icon icon="clock-outline" />}
          style={{ backgroundColor: theme.colors.surface }}
        />
        {errors.maxSession ? (
          <HelperText type="error">{errors.maxSession}</HelperText>
        ) : (
          <HelperText type="info">{tr("Between 10 and 360 minutes.")}</HelperText>
        )}
      </View>

      <View style={[styles.hint, { backgroundColor: theme.colors.surfaceVariant }]}>
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          Example: 4 training days with Monday, Tuesday, Thursday and Saturday selected leaves
          Wednesday, Friday and Sunday as rest days.
        </Text>
      </View>
    </OnboardingShell>
  );
}

const styles = StyleSheet.create({
  section: {
    gap: spacing.sm,
  },
  hint: {
    padding: spacing.md,
    borderRadius: radius.md,
  },
});
