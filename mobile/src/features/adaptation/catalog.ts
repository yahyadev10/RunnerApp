import type { ComponentProps } from "react";
import type { Ionicons } from "@expo/vector-icons";

import type { AdaptationDecision } from "@/types/adaptation";

type IconName = ComponentProps<typeof Ionicons>["name"];

export const ADAPTATION_LABELS: Record<AdaptationDecision, string> = {
  MAINTAIN: "Plan maintained",
  PROGRESS: "Progressive load",
  REDUCE: "Load reduced",
  RECOVER: "Recovery prioritized",
  REASSESS: "Plan review needed",
};

export const ADAPTATION_ICONS: Record<AdaptationDecision, IconName> = {
  MAINTAIN: "shield-checkmark-outline",
  PROGRESS: "trending-up-outline",
  REDUCE: "remove-circle-outline",
  RECOVER: "medkit-outline",
  REASSESS: "refresh-circle-outline",
};

export const ADAPTATION_DESCRIPTIONS: Record<AdaptationDecision, string> = {
  MAINTAIN: "No change was justified by the recent data.",
  PROGRESS: "One future session received a small, controlled volume increase.",
  REDUCE: "Upcoming load was eased to protect recovery.",
  RECOVER: "Hard work was replaced by recovery running.",
  REASSESS: "Consistency or schedule needs review before adding load.",
};
