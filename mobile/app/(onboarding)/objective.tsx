import { tr } from "@/i18n";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import { HelperText, Text, TextInput, useTheme } from "react-native-paper";

import { DurationInput } from "@/features/onboarding/DurationInput";
import { OBJECTIVE_OPTIONS, RACE_OBJECTIVES } from "@/features/onboarding/catalog";
import { OnboardingShell } from "@/features/onboarding/OnboardingShell";
import { OptionCard } from "@/features/onboarding/OptionCard";
import { isFutureDate, toggleItem } from "@/features/onboarding/validation";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { radius, spacing } from "@/theme";
import type { ObjectiveType } from "@/types/onboarding";

export default function ObjectiveScreen() {
  const theme = useTheme();
  const router = useRouter();
  const data = useOnboardingStore((state) => state.data);
  const update = useOnboardingStore((state) => state.update);
  const saveDraft = useOnboardingStore((state) => state.saveDraft);
  const saving = useOnboardingStore((state) => state.saving);
  const storeError = useOnboardingStore((state) => state.error);
  const [error, setError] = useState<string | null>(null);
  const [dateError, setDateError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const hasRace = data.objectives.some((objective) => RACE_OBJECTIVES.includes(objective));

  function toggleObjective(objective: ObjectiveType) {
    update({ objectives: toggleItem(data.objectives, objective) });
    setError(null);
  }

  async function onNext() {
    setError(null);
    setDateError(null);

    if (data.objectives.length === 0) {
      setError(tr("Select at least one objective."));
      return;
    }
    if (hasRace) {
      if (!data.targetRaceDate) {
        setDateError(tr("A target race date is required for a race objective."));
        return;
      }
      if (!isFutureDate(data.targetRaceDate)) {
        setDateError(tr("Use a future date in YYYY-MM-DD format."));
        return;
      }
    }

    setLoading(true);
    try {
      await saveDraft();
      router.push("/experience");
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
      router.replace("/welcome");
    }
  }

  return (
    <OnboardingShell
      step={2}
      title={tr("What are you training for?")}
      subtitle={tr("Select every goal that matters. Your weekly structure and workout types will be derived from this choice.")}
      onBack={goBack}
      onNext={() => void onNext()}
      nextLoading={loading || saving}
      error={storeError ?? error}
    >
      <View style={styles.list}>
        {OBJECTIVE_OPTIONS.map((option) => (
          <OptionCard
            key={option.value}
            label={option.label}
            description={option.description}
            icon={option.icon}
            selected={data.objectives.includes(option.value)}
            onPress={() => toggleObjective(option.value)}
          />
        ))}
      </View>

      {hasRace ? (
        <View
          style={[
            styles.raceCard,
            { backgroundColor: theme.colors.surfaceVariant, borderColor: theme.colors.outlineVariant },
          ]}
        >
          <Text variant="titleSmall">{tr("Race details")}</Text>
          <TextInput
            label={tr("Target race date")}
            mode="outlined"
            value={data.targetRaceDate ?? ""}
            onChangeText={(value) => {
              update({ targetRaceDate: value.trim() || null });
              setDateError(null);
            }}
            placeholder="YYYY-MM-DD"
            autoCapitalize="none"
            autoCorrect={false}
            error={Boolean(dateError)}
            left={<TextInput.Icon icon="calendar-outline" />}
            style={{ backgroundColor: theme.colors.surface }}
          />
          {dateError ? <HelperText type="error">{dateError}</HelperText> : null}
          <DurationInput
            label={tr("Target finishing time (optional)")}
            value={data.targetTimeSeconds}
            onChange={(seconds) => update({ targetTimeSeconds: seconds })}
            helper={tr("Enter hours, minutes and seconds, for example 1:45:00.")}
          />
        </View>
      ) : null}

      <View style={[styles.hint, { backgroundColor: theme.colors.primaryContainer }]}>
        <Text variant="bodySmall" style={{ color: theme.colors.onPrimaryContainer }}>
          Multiple goals are supported. PacePilot keeps one coherent plan and prioritizes your
          primary race when dates are provided.
        </Text>
      </View>
    </OnboardingShell>
  );
}

const styles = StyleSheet.create({
  list: {
    gap: spacing.sm,
  },
  raceCard: {
    gap: spacing.sm,
    padding: spacing.md,
    borderRadius: radius.md,
    borderWidth: 1,
    marginTop: spacing.xs,
  },
  hint: {
    padding: spacing.md,
    borderRadius: radius.md,
    marginTop: spacing.xs,
  },
});
