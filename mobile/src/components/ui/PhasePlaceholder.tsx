import type { ComponentProps } from "react";
import { StyleSheet, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { Text, useTheme } from "react-native-paper";

import { radius, spacing } from "@/theme";

type IconName = ComponentProps<typeof Ionicons>["name"];

interface PhasePlaceholderProps {
  icon: IconName;
  phase: string;
  title: string;
  description: string;
}

export function PhasePlaceholder({ icon, phase, title, description }: PhasePlaceholderProps) {
  const theme = useTheme();

  return (
    <View style={styles.container}>
      <View
        style={[
          styles.iconWrap,
          { backgroundColor: theme.colors.primaryContainer },
        ]}
      >
        <Ionicons name={icon} size={34} color={theme.colors.primary} />
      </View>
      <Text variant="labelMedium" style={{ color: theme.colors.primary, letterSpacing: 1.4 }}>
        {phase.toUpperCase()}
      </Text>
      <Text variant="headlineSmall" style={styles.title}>
        {title}
      </Text>
      <Text
        variant="bodyMedium"
        style={[styles.description, { color: theme.colors.onSurfaceVariant }]}
      >
        {description}
      </Text>
      <View
        style={[
          styles.note,
          { backgroundColor: theme.colors.surfaceVariant },
        ]}
      >
        <Ionicons name="lock-closed-outline" size={15} color={theme.colors.onSurfaceVariant} />
        <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
          This module is intentionally empty until its phase is implemented. No demo data is shown.
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    paddingTop: spacing.xxl,
    paddingHorizontal: spacing.md,
    gap: spacing.sm,
  },
  iconWrap: {
    width: 76,
    height: 76,
    borderRadius: radius.lg,
    alignItems: "center",
    justifyContent: "center",
    marginBottom: spacing.sm,
  },
  title: {
    textAlign: "center",
  },
  description: {
    textAlign: "center",
    maxWidth: 340,
    lineHeight: 22,
  },
  note: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.xs,
    paddingVertical: spacing.sm,
    paddingHorizontal: spacing.md,
    borderRadius: radius.md,
    marginTop: spacing.md,
  },
});
