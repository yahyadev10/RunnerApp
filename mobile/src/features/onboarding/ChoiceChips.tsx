import { Pressable, StyleSheet, View } from "react-native";
import { Text, useTheme } from "react-native-paper";

import { spacing } from "@/theme";

interface ChipOption<T extends string> {
  value: T;
  label: string;
}

interface ChoiceChipsProps<T extends string> {
  options: ChipOption<T>[];
  selected: T[];
  onToggle: (value: T) => void;
  disabledValues?: T[];
}

export function ChoiceChips<T extends string>({
  options,
  selected,
  onToggle,
  disabledValues = [],
}: ChoiceChipsProps<T>) {
  const theme = useTheme();

  return (
    <View style={styles.wrap}>
      {options.map((option) => {
        const isSelected = selected.includes(option.value);
        const isDisabled = disabledValues.includes(option.value);
        return (
          <Pressable
            key={option.value}
            onPress={() => onToggle(option.value)}
            disabled={isDisabled}
            accessibilityRole="checkbox"
            accessibilityState={{ checked: isSelected, disabled: isDisabled }}
            style={[
              styles.chip,
              {
                backgroundColor: isSelected
                  ? theme.colors.primary
                  : theme.colors.surface,
                borderColor: isSelected ? theme.colors.primary : theme.colors.outlineVariant,
                opacity: isDisabled ? 0.4 : 1,
              },
            ]}
          >
            <Text
              variant="labelLarge"
              style={{ color: isSelected ? theme.colors.onPrimary : theme.colors.onSurface }}
            >
              {option.label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: spacing.sm,
  },
  chip: {
    minWidth: 54,
    paddingVertical: 10,
    paddingHorizontal: spacing.md,
    borderRadius: 999,
    borderWidth: 1.5,
    alignItems: "center",
  },
});
