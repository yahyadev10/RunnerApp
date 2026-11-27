import { Redirect, Stack } from "expo-router";

import { useAuthStore } from "@/stores/auth-store";
import { useOnboardingStore } from "@/stores/onboarding-store";

export default function AuthLayout() {
  const status = useAuthStore((state) => state.status);
  const onboardingStatus = useOnboardingStore((state) => state.status);

  if (status === "authenticated") {
    return <Redirect href={onboardingStatus === "complete" ? "/" : "/welcome"} />;
  }

  return <Stack screenOptions={{ headerShown: false, animation: "fade" }} />;
}
