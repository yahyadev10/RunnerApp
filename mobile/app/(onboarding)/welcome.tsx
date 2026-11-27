import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import {
  HelperText,
  SegmentedButtons,
  Text,
  TextInput,
  useTheme,
} from "react-native-paper";

import { OnboardingShell } from "@/features/onboarding/OnboardingShell";
import {
  isValidTimeZone,
  toDecimal,
  toInteger,
} from "@/features/onboarding/validation";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { spacing } from "@/theme";
import type { PreferredLanguage } from "@/types/onboarding";

interface Errors {
  fullName?: string;
  age?: string;
  weightKg?: string;
  heightCm?: string;
  timeZone?: string;
}

export default function WelcomeScreen() {
  const theme = useTheme();
  const router = useRouter();
  const data = useOnboardingStore((state) => state.data);
  const update = useOnboardingStore((state) => state.update);
  const saveDraft = useOnboardingStore((state) => state.saveDraft);
  const saving = useOnboardingStore((state) => state.saving);
  const storeError = useOnboardingStore((state) => state.error);
  const [errors, setErrors] = useState<Errors>({});
  const [loading, setLoading] = useState(false);

  function validate(): boolean {
    const next: Errors = {};
    const fullName = data.fullName.trim();
    if (fullName.length < 2) {
      next.fullName = "Enter your name.";
    }
    if (data.age === null || data.age < 13 || data.age > 100) {
      next.age = "Age must be between 13 and 100.";
    }
    if (data.weightKg !== null && (data.weightKg < 20 || data.weightKg > 300)) {
      next.weightKg = "Weight must be between 20 and 300 kg.";
    }
    if (data.heightCm !== null && (data.heightCm < 80 || data.heightCm > 250)) {
      next.heightCm = "Height must be between 80 and 250 cm.";
    }
    if (!isValidTimeZone(data.timeZone)) {
      next.timeZone = "Enter a valid time zone, for example Europe/Paris.";
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  }

  async function onNext() {
    if (!validate()) {
      return;
    }
    update({ fullName: data.fullName.trim(), timeZone: data.timeZone.trim() });
    setLoading(true);
    try {
      await saveDraft();
      router.push("/objective");
    } catch {
      // The store exposes the error to the shell.
    } finally {
      setLoading(false);
    }
  }

  return (
    <OnboardingShell
      step={1}
      title="Let's build your coach"
      subtitle="Tell PacePilot who you are. Your plan will be built from these real details, never from generic defaults."
      onNext={() => void onNext()}
      nextLoading={loading || saving}
      error={storeError}
    >
      <TextInput
        label="Full name"
        mode="outlined"
        value={data.fullName}
        onChangeText={(value) => update({ fullName: value })}
        autoCapitalize="words"
        error={Boolean(errors.fullName)}
        left={<TextInput.Icon icon="account-outline" />}
        style={{ backgroundColor: theme.colors.surface }}
      />
      {errors.fullName ? <HelperText type="error">{errors.fullName}</HelperText> : null}

      <View style={styles.row}>
        <View style={styles.flex}>
          <TextInput
            label="Age"
            mode="outlined"
            value={data.age === null ? "" : String(data.age)}
            onChangeText={(value) => update({ age: toInteger(value) })}
            keyboardType="number-pad"
            error={Boolean(errors.age)}
            style={{ backgroundColor: theme.colors.surface }}
          />
          {errors.age ? <HelperText type="error">{errors.age}</HelperText> : null}
        </View>
        <View style={styles.flex}>
          <TextInput
            label="Time zone"
            mode="outlined"
            value={data.timeZone}
            onChangeText={(value) => update({ timeZone: value })}
            autoCapitalize="none"
            autoCorrect={false}
            error={Boolean(errors.timeZone)}
            style={{ backgroundColor: theme.colors.surface }}
          />
        </View>
      </View>
      {errors.timeZone ? <HelperText type="error">{errors.timeZone}</HelperText> : null}

      <View style={styles.row}>
        <View style={styles.flex}>
          <TextInput
            label="Weight (kg)"
            mode="outlined"
            value={data.weightKg === null ? "" : String(data.weightKg)}
            onChangeText={(value) => update({ weightKg: toDecimal(value) })}
            keyboardType="decimal-pad"
            error={Boolean(errors.weightKg)}
            style={{ backgroundColor: theme.colors.surface }}
          />
          {errors.weightKg ? <HelperText type="error">{errors.weightKg}</HelperText> : null}
        </View>
        <View style={styles.flex}>
          <TextInput
            label="Height (cm)"
            mode="outlined"
            value={data.heightCm === null ? "" : String(data.heightCm)}
            onChangeText={(value) => update({ heightCm: toDecimal(value) })}
            keyboardType="decimal-pad"
            error={Boolean(errors.heightCm)}
            style={{ backgroundColor: theme.colors.surface }}
          />
          {errors.heightCm ? <HelperText type="error">{errors.heightCm}</HelperText> : null}
        </View>
      </View>
      <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
        Weight and height are optional. They help estimate training load and energy needs.
      </Text>

      <View style={styles.section}>
        <Text variant="titleSmall">Preferred language</Text>
        <SegmentedButtons
          value={data.preferredLanguage}
          onValueChange={(value) =>
            update({ preferredLanguage: value as PreferredLanguage })
          }
          buttons={[
            { value: "en", label: "English", icon: "translate" },
            { value: "fr", label: "Français", icon: "translate" },
          ]}
        />
      </View>
    </OnboardingShell>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: "row",
    gap: spacing.sm,
  },
  flex: {
    flex: 1,
  },
  section: {
    gap: spacing.sm,
    marginTop: spacing.xs,
  },
});
