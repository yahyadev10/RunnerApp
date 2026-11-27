import type { ComponentProps } from "react";
import { Pressable, StyleSheet, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { Text, useTheme } from "react-native-paper";

import { radius, spacing } from "@/theme";

type IconName = ComponentProps<typeof Ionicons>["name"];

interface OptionCardProps {
  label: string;
  description?: string;
  icon?: IconName;
  selected: boolean;
  onPress: () => void;
}

export function OptionCard({ label, description, icon, selected, onPress }: OptionCardProps) {
  const theme = useTheme();

  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="checkbox"
      accessibilityState={{ checked: selected }}
      style={({ pressed }) => [
        styles.card,
        {
          backgroundColor: selected ? theme.colors.primaryContainer : theme.colors.surface,
          borderColor: selected ? theme.colors.primary : theme.colors.outlineVariant,
          opacity: pressed ? 0.85 : 1,
        },
      ]}
    >
      <View
        style={[
          styles.iconWrap,
          { backgroundColor: selected ? theme.colors.primary : theme.colors.surfaceVariant },
        ]}
      >
        <Ionicons
          name={icon ?? "ellipse-outline"}
          size={20}
          color={selected ? theme.colors.onPrimary : theme.colors.onSurfaceVariant}
        />
      </View>
      <View style={styles.textBlock}>
        <Text
          variant="titleSmall"
          style={{ color: selected ? theme.colors.onPrimaryContainer : theme.colors.onSurface }}
        >
          {label}
        </Text>
        {description ? (
          <Text
            variant="bodySmall"
            style={{
              color: selected
                ? theme.colors.onPrimaryContainer
                : theme.colors.onSurfaceVariant,
              opacity: 0.85,
            }}
          >
            {description}
          </Text>
        ) : null}
      </View>
      <Ionicons
        name={selected ? "checkmark-circle" : "ellipse-outline"}
        size={22}
        color={selected ? theme.colors.primary : theme.colors.outline}
      />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    borderWidth: 1.5,
    borderRadius: radius.md,
    padding: spacing.md,
  },
  iconWrap: {
    width: 40,
    height: 40,
    borderRadius: 12,
    alignItems: "center",
    justifyContent: "center",
  },
  textBlock: {
    flex: 1,
    gap: 2,
  },
});
