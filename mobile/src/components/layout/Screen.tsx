import type { ComponentProps, ReactNode } from "react";
import {
  ScrollView,
  StyleSheet,
  View,
  type StyleProp,
  type ViewStyle,
} from "react-native";
import { useTheme } from "react-native-paper";
import { SafeAreaView } from "react-native-safe-area-context";

import { spacing } from "@/theme";

type SafeAreaEdges = ComponentProps<typeof SafeAreaView>["edges"];

interface ScreenProps {
  children: ReactNode;
  scroll?: boolean;
  contentContainerStyle?: StyleProp<ViewStyle>;
  edges?: SafeAreaEdges;
}

export function Screen({
  children,
  scroll = true,
  contentContainerStyle,
  edges = ["top", "left", "right"],
}: ScreenProps) {
  const theme = useTheme();
  const containerStyle = [styles.safe, { backgroundColor: theme.colors.background }];
  const content = <View style={[styles.content, contentContainerStyle]}>{children}</View>;

  if (!scroll) {
    return (
      <SafeAreaView style={containerStyle} edges={edges}>
        {content}
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={containerStyle} edges={edges}>
      <ScrollView
        contentContainerStyle={styles.scrollContent}
        showsVerticalScrollIndicator={false}
        keyboardShouldPersistTaps="handled"
      >
        {content}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
  },
  scrollContent: {
    flexGrow: 1,
  },
  content: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.md,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
});
