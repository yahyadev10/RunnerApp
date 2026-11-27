import { Redirect, Stack } from "expo-router";

import { useAuthStore } from "@/stores/auth-store";
import { useOnboardingStore } from "@/stores/onboarding-store";

export default function WorkoutLayout() {
  const status = useAuthStore((state) => state.status);
  const onboardingStatus = useOnboardingStore((state) => state.status);

  if (status === "unauthenticated") {
    return <Redirect href="/login" />;
  }

  if (onboardingStatus !== "complete") {
    return <Redirect href="/welcome" />;
  }

  return <Stack screenOptions={{ headerShown: false }} />;
}
