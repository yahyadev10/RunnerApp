import { tr } from "@/i18n";
import "react-native-gesture-handler";
import "@/features/run/background-location";

import { useEffect, useMemo } from "react";
import {
  ActivityIndicator,
  StyleSheet,
  Text,
  View,
  useColorScheme,
} from "react-native";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { LinearGradient } from "expo-linear-gradient";
import { Stack } from "expo-router";
import { StatusBar } from "expo-status-bar";
import { PaperProvider } from "react-native-paper";
import { GestureHandlerRootView } from "react-native-gesture-handler";
import { SafeAreaProvider } from "react-native-safe-area-context";

import { useAuthStore } from "@/stores/auth-store";
import { useLanguageStore } from "@/stores/language-store";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { authGradient, buildTheme, spacing } from "@/theme";

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 30_000,
      refetchOnWindowFocus: false,
    },
  },
});

export default function RootLayout() {
  const colorScheme = useColorScheme();
  const theme = useMemo(() => buildTheme(colorScheme === "dark"), [colorScheme]);
  const status = useAuthStore((state) => state.status);
  const user = useAuthStore((state) => state.user);
  const hydrate = useAuthStore((state) => state.hydrate);
  const hydrateLanguage = useLanguageStore((state) => state.hydrate);
  const appLanguage = useLanguageStore((state) => state.language);
  const onboardingStatus = useOnboardingStore((state) => state.status);
  const loadOnboarding = useOnboardingStore((state) => state.load);
  const resetOnboarding = useOnboardingStore((state) => state.reset);

  useEffect(() => {
    void hydrate();
    void hydrateLanguage();
  }, [hydrate, hydrateLanguage]);

  useEffect(() => {
    if (status === "authenticated" && user) {
      void loadOnboarding(user);
    }
    if (status === "unauthenticated") {
      resetOnboarding();
    }
  }, [status, user?.id, loadOnboarding, resetOnboarding]);

  const booting =
    status === "loading" ||
    (status === "authenticated" &&
      (onboardingStatus === "unknown" || onboardingStatus === "loading"));

  return (
    <GestureHandlerRootView style={styles.flex}>
      <SafeAreaProvider>
        <QueryClientProvider client={queryClient}>
          <PaperProvider theme={theme}>
            <StatusBar style={theme.dark ? "light" : "dark"} />
            {booting ? (
              <SplashView dark={theme.dark} />
            ) : (
              <Stack
                key={appLanguage}
                screenOptions={{
                  headerShown: false,
                  contentStyle: { backgroundColor: theme.colors.background },
                }}
              />
            )}
          </PaperProvider>
        </QueryClientProvider>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}

function SplashView({ dark }: { dark: boolean }) {
  return (
    <LinearGradient colors={authGradient(dark)} style={styles.splash}>
      <View style={styles.splashLogo}>
        <Text style={styles.splashLogoMark}>P</Text>
      </View>
      <Text style={styles.splashTitle}>{tr("PacePilot AI")}</Text>
      <Text style={styles.splashSubtitle}>{tr("Preparing your coach…")}</Text>
      <ActivityIndicator color="#5CF2B4" style={styles.splashSpinner} />
    </LinearGradient>
  );
}

const styles = StyleSheet.create({
  flex: {
    flex: 1,
  },
  splash: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: spacing.xs,
  },
  splashLogo: {
    width: 72,
    height: 72,
    borderRadius: 24,
    backgroundColor: "#5CF2B4",
    alignItems: "center",
    justifyContent: "center",
    marginBottom: spacing.sm,
  },
  splashLogoMark: {
    fontSize: 38,
    fontWeight: "800",
    color: "#042018",
  },
  splashTitle: {
    fontSize: 24,
    fontWeight: "800",
    color: "#F7FFFB",
    letterSpacing: 0.4,
  },
  splashSubtitle: {
    fontSize: 14,
    color: "rgba(247, 255, 251, 0.72)",
  },
  splashSpinner: {
    marginTop: spacing.lg,
  },
});
