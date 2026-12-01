import { tr } from "@/i18n";
import { useEffect, type ComponentProps } from "react";
import { AppState } from "react-native";
import { Redirect, Tabs } from "expo-router";
import { useQueryClient } from "@tanstack/react-query";
import { Ionicons } from "@expo/vector-icons";
import { useTheme } from "react-native-paper";

import { syncPendingWorkouts } from "@/services/workout-sync";
import { useAuthStore } from "@/stores/auth-store";
import { useOnboardingStore } from "@/stores/onboarding-store";

type IconName = ComponentProps<typeof Ionicons>["name"];

const ICONS: Record<string, { active: IconName; inactive: IconName }> = {
  index: { active: "home", inactive: "home-outline" },
  training: { active: "calendar", inactive: "calendar-outline" },
  run: { active: "play-circle", inactive: "play-circle-outline" },
  progress: { active: "stats-chart", inactive: "stats-chart-outline" },
  coach: { active: "chatbubbles", inactive: "chatbubbles-outline" },
};

export default function TabsLayout() {
  const theme = useTheme();
  const queryClient = useQueryClient();
  const status = useAuthStore((state) => state.status);
  const user = useAuthStore((state) => state.user);
  const onboardingStatus = useOnboardingStore((state) => state.status);

  const userId = user?.id ?? null;

  useEffect(() => {
    if (!userId) {
      return;
    }
    const syncUserId = userId;
    let active = true;
    async function sync() {
      const summary = await syncPendingWorkouts(syncUserId);
      if (active && summary.synced > 0) {
        void queryClient.invalidateQueries({ queryKey: ["training-plan"] });
        void queryClient.invalidateQueries({ queryKey: ["workout"] });
        void queryClient.invalidateQueries({ queryKey: ["performance"] });
      }
    }
    void sync();
    const subscription = AppState.addEventListener("change", (state) => {
      if (state === "active") {
        void sync();
      }
    });
    return () => {
      active = false;
      subscription.remove();
    };
  }, [queryClient, userId]);

  if (status === "unauthenticated") {
    return <Redirect href="/login" />;
  }

  if (onboardingStatus !== "complete") {
    return <Redirect href="/welcome" />;
  }

  return (
    <Tabs
      screenOptions={({ route }) => ({
        headerShown: false,
        tabBarActiveTintColor: theme.colors.primary,
        tabBarInactiveTintColor: theme.colors.onSurfaceVariant,
        tabBarStyle: {
          backgroundColor: theme.colors.surface,
          borderTopColor: theme.colors.outlineVariant,
          borderTopWidth: 1,
          height: 64,
          paddingTop: 6,
          paddingBottom: 8,
        },
        tabBarLabelStyle: {
          fontSize: 11,
          fontWeight: "600",
        },
        tabBarIcon: ({ color, size, focused }) => {
          const icons = ICONS[route.name] ?? ICONS.index;
          return (
            <Ionicons
              name={focused ? (icons?.active ?? "ellipse") : (icons?.inactive ?? "ellipse-outline")}
              size={size}
              color={color}
            />
          );
        },
      })}
    >
      <Tabs.Screen name="index" options={{ title: tr("Home") }} />
      <Tabs.Screen name="training" options={{ title: tr("Training") }} />
      <Tabs.Screen name="run" options={{ title: tr("Run") }} />
      <Tabs.Screen name="progress" options={{ title: tr("Progress") }} />
      <Tabs.Screen name="coach" options={{ title: tr("Coach") }} />
    </Tabs>
  );
}
