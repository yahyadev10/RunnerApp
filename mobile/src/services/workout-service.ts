import type {
  CompletedWorkout,
  CompletedWorkoutPayload,
  WorkoutFeedback,
  WorkoutFeedbackPayload,
} from "@/types/workout";

import { api } from "./api";

export const workoutService = {
  async create(payload: CompletedWorkoutPayload): Promise<CompletedWorkout> {
    const { data } = await api.post<CompletedWorkout>("/workouts", payload);
    return data;
  },

  async completePlanned(
    plannedWorkoutId: string,
    payload: CompletedWorkoutPayload,
  ): Promise<CompletedWorkout> {
    const { data } = await api.post<CompletedWorkout>(
      `/workouts/${plannedWorkoutId}/complete`,
      { ...payload, plannedWorkoutId },
    );
    return data;
  },

  async saveFeedback(
    completedWorkoutId: string,
    payload: WorkoutFeedbackPayload,
  ): Promise<WorkoutFeedback> {
    const { data } = await api.post<WorkoutFeedback>(
      `/workouts/${completedWorkoutId}/feedback`,
      payload,
    );
    return data;
  },

  async history(limit = 20): Promise<CompletedWorkout[]> {
    const { data } = await api.get<CompletedWorkout[]>("/workouts/completed", {
      params: { limit },
    });
    return data;
  },

  async completed(workoutId: string): Promise<CompletedWorkout> {
    const { data } = await api.get<CompletedWorkout>(`/workouts/completed/${workoutId}`);
    return data;
  },
};
