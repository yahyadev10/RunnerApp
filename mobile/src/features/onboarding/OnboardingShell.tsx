import { tr } from "@/i18n";
import type { ReactNode } from "react";
import {
  KeyboardAvoidingView,
  Platform,
  ScrollView,
  StyleSheet,
  View,
} from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useRouter } from "expo-router";
import {
  Button,
  HelperText,
  IconButton,
  ProgressBar,
  Text,
  useTheme,
} from "react-native-paper";
import { SafeAreaView } from "react-native-safe-area-context";

import { spacing } from "@/theme";

interface OnboardingShellProps {
  step: number;
  title: string;
  subtitle?: string;
  children: ReactNode;
  onBack?: () => void;
  onNext: () => void;
  nextLabel?: string;
  nextLoading?: boolean;
  nextDisabled?: boolean;
  error?: string | null;
}

const TOTAL_STEPS = 5;

export function OnboardingShell({
  step,
  title,
  subtitle,
  children,
  onBack,
  onNext,
  nextLabel = tr("Save & continue"),
  nextLoading = false,
  nextDisabled = false,
  error,
}: OnboardingShellProps) {
  const theme = useTheme();
  const router = useRouter();

  return (
    <SafeAreaView
      style={[styles.safe, { backgroundColor: theme.colors.background }]}
      edges={["top", "left", "right", "bottom"]}
    >
      <KeyboardAvoidingView
        behavior={Platform.OS === "ios" ? "padding" : undefined}
        style={styles.flex}
      >
        <View style={styles.header}>
          {onBack ? (
            <IconButton icon="arrow-left" onPress={onBack} accessibilityLabel={tr("Go back")} />
          ) : (
            <IconButton
              icon="close"
              onPress={() => router.replace("/profile")}
              accessibilityLabel={tr("Close onboarding")}
            />
          )}
          <View style={styles.headerCenter}>
            <Text variant="labelSmall" style={{ color: theme.colors.primary, letterSpacing: 1.4 }}>
              {tr(`STEP ${step} OF ${TOTAL_STEPS}`)}
            </Text>
            <ProgressBar
              progress={step / TOTAL_STEPS}
              color={theme.colors.primary}
              style={styles.progress}
            />
          </View>
          <View style={styles.headerSpacer} />
        </View>

        <ScrollView
          contentContainerStyle={styles.scroll}
          keyboardShouldPersistTaps="handled"
          showsVerticalScrollIndicator={false}
        >
          <View style={styles.titleBlock}>
            <Text variant="headlineMedium" style={styles.title}>
              {title}
            </Text>
            {subtitle ? (
              <Text
                variant="bodyMedium"
                style={[styles.subtitle, { color: theme.colors.onSurfaceVariant }]}
              >
                {subtitle}
              </Text>
            ) : null}
          </View>

          {children}
        </ScrollView>

        <View
          style={[
            styles.footer,
            {
              borderTopColor: theme.colors.outlineVariant,
              backgroundColor: theme.colors.background,
            },
          ]}
        >
          {error ? (
            <View style={styles.errorRow}>
              <Ionicons name="alert-circle-outline" size={16} color={theme.colors.error} />
              <Text variant="bodySmall" style={{ color: theme.colors.error, flex: 1 }}>
                {error}
              </Text>
            </View>
          ) : null}
          <Button
            mode="contained"
            onPress={onNext}
            loading={nextLoading}
            disabled={nextLoading || nextDisabled}
            contentStyle={styles.buttonContent}
            style={styles.button}
          >
            {nextLabel}
          </Button>
        </View>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
  },
  flex: {
    flex: 1,
  },
  header: {
    flexDirection: "row",
    alignItems: "center",
    paddingHorizontal: spacing.sm,
    paddingTop: spacing.xs,
  },
  headerCenter: {
    flex: 1,
    gap: 6,
  },
  progress: {
    height: 6,
    borderRadius: 999,
  },
  headerSpacer: {
    width: 48,
  },
  scroll: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  titleBlock: {
    gap: spacing.xs,
    marginBottom: spacing.xs,
  },
  title: {
    fontWeight: "800",
    letterSpacing: -0.4,
  },
  subtitle: {
    lineHeight: 22,
  },
  footer: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.sm,
    borderTopWidth: 1,
    gap: spacing.xs,
  },
  errorRow: {
    flexDirection: "row",
    alignItems: "flex-start",
    gap: spacing.xs,
    paddingHorizontal: spacing.xs,
  },
  button: {
    borderRadius: 14,
  },
  buttonContent: {
    height: 54,
  },
});
