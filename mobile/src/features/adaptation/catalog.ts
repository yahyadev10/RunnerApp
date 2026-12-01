import type { ComponentProps } from "react";
import type { Ionicons } from "@expo/vector-icons";

import type { AdaptationDecision } from "@/types/adaptation";

type IconName = ComponentProps<typeof Ionicons>["name"];

export const ADAPTATION_LABELS: Record<AdaptationDecision, string> = {
  MAINTAIN: "On track",
  PROGRESS: "Small step forward",
  REDUCE: "Eased this week",
  RECOVER: "Recovery first",
  REASSESS: "Plan check-in",
};

export const ADAPTATION_ICONS: Record<AdaptationDecision, IconName> = {
  MAINTAIN: "shield-checkmark-outline",
  PROGRESS: "trending-up-outline",
  REDUCE: "remove-circle-outline",
  RECOVER: "medkit-outline",
  REASSESS: "refresh-circle-outline",
};

export const ADAPTATION_DESCRIPTIONS: Record<AdaptationDecision, string> = {
  MAINTAIN: "Your plan is on track. No changes needed after your recent runs.",
  PROGRESS: "One upcoming session will be a little longer. Intensity stays the same.",
  REDUCE: "We eased the next sessions to help you stay fresh.",
  RECOVER: "We swapped hard work for easy running to help you recover.",
  REASSESS: "Let's check your schedule before adding more.",
};
