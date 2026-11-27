export type AdaptationDecision =
  | "MAINTAIN"
  | "PROGRESS"
  | "REDUCE"
  | "RECOVER"
  | "REASSESS";

export interface TrainingAdaptation {
  id: string;
  decision: AdaptationDecision;
  reason: string;
  trainingPlanId: string | null;
  plannedWorkoutId: string | null;
  previousState: Record<string, unknown> | null;
  updatedState: Record<string, unknown> | null;
  parametersChanged: string[];
  safetyConsiderations: string | null;
  createdAt: string;
}
