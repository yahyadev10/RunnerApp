import { tr } from "@/i18n";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import {
  HelperText,
  IconButton,
  Text,
  TextInput,
  useTheme,
} from "react-native-paper";

import { ChoiceChips } from "@/features/onboarding/ChoiceChips";
import { DurationInput } from "@/features/onboarding/DurationInput";
import {
  DISTANCE_OPTIONS,
  EXPERIENCE_OPTIONS,
} from "@/features/onboarding/catalog";
import { OnboardingShell } from "@/features/onboarding/OnboardingShell";
import { OptionCard } from "@/features/onboarding/OptionCard";
import { toDecimal, toInteger } from "@/features/onboarding/validation";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { radius, spacing } from "@/theme";
import type {
  DistanceLabel,
  ExperienceLevel,
  PersonalRecord,
} from "@/types/onboarding";

interface Errors {
  experienceLevel?: string;
  experienceMonths?: string;
  weeklyFrequency?: string;
  distances?: string;
  records?: string;
}

export default function ExperienceScreen() {
  const theme = useTheme();
  const router = useRouter();
  const data = useOnboardingStore((state) => state.data);
  const update = useOnboardingStore((state) => state.update);
  const saveDraft = useOnboardingStore((state) => state.saveDraft);
  const saving = useOnboardingStore((state) => state.saving);
  const storeError = useOnboardingStore((state) => state.error);
  const [errors, setErrors] = useState<Errors>({});
  const [loading, setLoading] = useState(false);

  function setLevel(level: ExperienceLevel) {
    update({ experienceLevel: level });
    setErrors((current) => ({ ...current, experienceLevel: undefined }));
  }

  function addRecord() {
    const used = data.personalRecords.map((record) => record.distanceLabel);
    const next = DISTANCE_OPTIONS.find((option) => !used.includes(option.value));
    if (!next) {
      return;
    }
    update({
      personalRecords: [
        ...data.personalRecords,
        { distanceLabel: next.value, timeSeconds: 0, achievedOn: null },
      ],
    });
    setErrors((current) => ({ ...current, records: undefined }));
  }

  function updateRecord(index: number, patch: Partial<PersonalRecord>) {
    update({
      personalRecords: data.personalRecords.map((record, currentIndex) =>
        currentIndex === index ? { ...record, ...patch } : record,
      ),
    });
  }

  function removeRecord(index: number) {
    update({
      personalRecords: data.personalRecords.filter((_, currentIndex) => currentIndex !== index),
    });
  }

  function validate(): boolean {
    const next: Errors = {};
    if (!data.experienceLevel) {
      next.experienceLevel = "Select your running experience.";
    }
    if (data.experienceMonths !== null && (data.experienceMonths < 0 || data.experienceMonths > 720)) {
      next.experienceMonths = "Enter a value between 0 and 720 months.";
    }
    if (data.weeklyFrequency !== null && (data.weeklyFrequency < 0 || data.weeklyFrequency > 14)) {
      next.weeklyFrequency = "Enter a value between 0 and 14.";
    }
    if (
      data.avgWeeklyDistanceKm !== null &&
      (data.avgWeeklyDistanceKm < 0 || data.avgWeeklyDistanceKm > 500)
    ) {
      next.distances = "Weekly distance must be between 0 and 500 km.";
    }
    if (
      data.comfortableDistanceKm !== null &&
      (data.comfortableDistanceKm < 0 || data.comfortableDistanceKm > 200)
    ) {
      next.distances = "Comfortable distance must be between 0 and 200 km.";
    }
    if (data.personalRecords.some((record) => record.timeSeconds <= 0)) {
      next.records = "Enter a valid time for every personal record.";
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
      router.push("/availability");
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
      router.replace("/objective");
    }
  }

  return (
    <OnboardingShell
      step={3}
      title={tr("Your running background")}
      subtitle={tr("These numbers set your starting volume and pace. Use your real habits, even if they feel modest.")}
      onBack={goBack}
      onNext={() => void onNext()}
      nextLoading={loading || saving}
      error={storeError}
    >
      <View style={styles.list}>
        {EXPERIENCE_OPTIONS.map((option) => (
          <OptionCard
            key={option.value}
            label={option.label}
            description={option.description}
            icon={option.icon}
            selected={data.experienceLevel === option.value}
            onPress={() => setLevel(option.value)}
          />
        ))}
      </View>
      {errors.experienceLevel ? (
        <HelperText type="error">{errors.experienceLevel}</HelperText>
      ) : null}

      <View style={styles.row}>
        <View style={styles.flex}>
          <TextInput
            label={tr("Running for (months)")}
            mode="outlined"
            value={data.experienceMonths === null ? "" : String(data.experienceMonths)}
            onChangeText={(value) => update({ experienceMonths: toInteger(value) })}
            keyboardType="number-pad"
            error={Boolean(errors.experienceMonths)}
            style={{ backgroundColor: theme.colors.surface }}
          />
          {errors.experienceMonths ? (
            <HelperText type="error">{errors.experienceMonths}</HelperText>
          ) : null}
        </View>
        <View style={styles.flex}>
          <TextInput
            label={tr("Runs per week")}
            mode="outlined"
            value={data.weeklyFrequency === null ? "" : String(data.weeklyFrequency)}
            onChangeText={(value) => update({ weeklyFrequency: toInteger(value) })}
            keyboardType="number-pad"
            error={Boolean(errors.weeklyFrequency)}
            style={{ backgroundColor: theme.colors.surface }}
          />
          {errors.weeklyFrequency ? (
            <HelperText type="error">{errors.weeklyFrequency}</HelperText>
          ) : null}
        </View>
      </View>

      <View style={styles.row}>
        <View style={styles.flex}>
          <TextInput
            label={tr("Weekly distance (km)")}
            mode="outlined"
            value={
              data.avgWeeklyDistanceKm === null ? "" : String(data.avgWeeklyDistanceKm)
            }
            onChangeText={(value) => update({ avgWeeklyDistanceKm: toDecimal(value) })}
            keyboardType="decimal-pad"
            error={Boolean(errors.distances)}
            style={{ backgroundColor: theme.colors.surface }}
          />
        </View>
        <View style={styles.flex}>
          <TextInput
            label={tr("Comfortable run (km)")}
            mode="outlined"
            value={
              data.comfortableDistanceKm === null
                ? ""
                : String(data.comfortableDistanceKm)
            }
            onChangeText={(value) => update({ comfortableDistanceKm: toDecimal(value) })}
            keyboardType="decimal-pad"
            error={Boolean(errors.distances)}
            style={{ backgroundColor: theme.colors.surface }}
          />
        </View>
      </View>
      {errors.distances ? <HelperText type="error">{errors.distances}</HelperText> : null}

      <View
        style={[
          styles.recordsCard,
          { backgroundColor: theme.colors.surfaceVariant, borderColor: theme.colors.outlineVariant },
        ]}
      >
        <View style={styles.rowBetween}>
          <View style={styles.flex}>
            <Text variant="titleSmall">{tr("Personal bests (optional)")}</Text>
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              {tr("Only add times you have actually run.")}
            </Text>
          </View>
          <IconButton
            icon="plus"
            mode="contained-tonal"
            onPress={addRecord}
            disabled={data.personalRecords.length >= DISTANCE_OPTIONS.length}
            accessibilityLabel={tr("Add a personal record")}
          />
        </View>

        {data.personalRecords.map((record, index) => {
          const usedByOthers = data.personalRecords
            .filter((_, currentIndex) => currentIndex !== index)
            .map((item) => item.distanceLabel);
          return (
            <View key={`${record.distanceLabel}-${index}`} style={styles.recordRow}>
              <View style={styles.rowBetween}>
                <Text variant="labelLarge">Record {index + 1}</Text>
                <IconButton
                  icon="trash-can-outline"
                  size={20}
                  onPress={() => removeRecord(index)}
                  accessibilityLabel="Remove personal record"
                />
              </View>
              <ChoiceChips<DistanceLabel>
                options={DISTANCE_OPTIONS}
                selected={[record.distanceLabel]}
                onToggle={(value) => {
                  if (!usedByOthers.includes(value)) {
                    updateRecord(index, { distanceLabel: value });
                  }
                }}
                disabledValues={usedByOthers}
              />
              <DurationInput
                label={tr("Time")}
                value={record.timeSeconds > 0 ? record.timeSeconds : null}
                onChange={(seconds) =>
                  updateRecord(index, { timeSeconds: seconds ?? 0 })
                }
                error={errors.records ? record.timeSeconds <= 0 : false}
              />
            </View>
          );
        })}
        {errors.records ? <HelperText type="error">{errors.records}</HelperText> : null}
      </View>
    </OnboardingShell>
  );
}

const styles = StyleSheet.create({
  list: {
    gap: spacing.sm,
  },
  row: {
    flexDirection: "row",
    gap: spacing.sm,
  },
  flex: {
    flex: 1,
  },
  rowBetween: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.sm,
  },
  recordsCard: {
    gap: spacing.sm,
    padding: spacing.md,
    borderRadius: radius.md,
    borderWidth: 1,
  },
  recordRow: {
    gap: spacing.xs,
    paddingVertical: spacing.xs,
  },
});
