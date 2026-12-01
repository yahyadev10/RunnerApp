import { tr } from "@/i18n";
import type { ReactNode } from "react";
import {
  KeyboardAvoidingView,
  Platform,
  ScrollView,
  StyleSheet,
  View,
} from "react-native";
import { LinearGradient } from "expo-linear-gradient";
import { Text, useTheme } from "react-native-paper";
import { SafeAreaView } from "react-native-safe-area-context";

import { LanguageToggle } from "@/components/ui/LanguageToggle";
import { authGradient, radius, spacing } from "@/theme";

interface AuthShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  footer?: ReactNode;
}

export function AuthShell({ title, subtitle, children, footer }: AuthShellProps) {
  const theme = useTheme();

  return (
    <LinearGradient colors={authGradient(theme.dark)} style={styles.gradient}>
      <SafeAreaView style={styles.safe} edges={["top", "left", "right", "bottom"]}>
        <KeyboardAvoidingView
          behavior={Platform.OS === "ios" ? "padding" : undefined}
          style={styles.flex}
        >
          <ScrollView
            contentContainerStyle={styles.scroll}
            keyboardShouldPersistTaps="handled"
            showsVerticalScrollIndicator={false}
          >
            <View style={styles.brandRow}>
              <View style={[styles.logo, { backgroundColor: theme.colors.primary }]}>
                <Text style={[styles.logoMark, { color: theme.colors.onPrimary }]}>P</Text>
              </View>
              <Text variant="titleMedium" style={styles.brandName}>
                {tr("PacePilot AI")}
              </Text>
            </View>

            <View style={styles.languageRow}>
              <LanguageToggle />
            </View>

            <Text variant="displaySmall" style={styles.title}>
              {title}
            </Text>
            <Text variant="bodyLarge" style={styles.subtitle}>
              {subtitle}
            </Text>

            <View style={[styles.card, { backgroundColor: theme.colors.surface }]}>
              {children}
            </View>

            {footer ? <View style={styles.footer}>{footer}</View> : null}
          </ScrollView>
        </KeyboardAvoidingView>
      </SafeAreaView>
    </LinearGradient>
  );
}

const styles = StyleSheet.create({
  gradient: {
    flex: 1,
  },
  safe: {
    flex: 1,
  },
  flex: {
    flex: 1,
  },
  scroll: {
    flexGrow: 1,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.xl,
    paddingBottom: spacing.xl,
    justifyContent: "center",
  },
  brandRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    marginBottom: spacing.xl,
  },
  logo: {
    width: 42,
    height: 42,
    borderRadius: radius.md,
    alignItems: "center",
    justifyContent: "center",
  },
  logoMark: {
    fontSize: 22,
    fontWeight: "800",
  },
  brandName: {
    color: "#F2FFF8",
    fontWeight: "700",
    letterSpacing: 0.4,
  },
  languageRow: {
    alignSelf: "flex-start",
    marginBottom: spacing.md,
  },
  title: {
    color: "#F7FFFB",
    fontWeight: "800",
    letterSpacing: -0.5,
  },
  subtitle: {
    color: "rgba(247, 255, 251, 0.78)",
    marginTop: spacing.xs,
    marginBottom: spacing.lg,
    lineHeight: 24,
  },
  card: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    gap: spacing.sm,
    shadowColor: "#000000",
    shadowOpacity: 0.18,
    shadowRadius: 24,
    shadowOffset: { width: 0, height: 12 },
    elevation: 8,
  },
  footer: {
    marginTop: spacing.lg,
    alignItems: "center",
  },
});
