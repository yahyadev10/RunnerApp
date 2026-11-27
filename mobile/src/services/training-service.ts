import type { TrainingPlan, Workout } from "@/types/training";

import { api } from "./api";

export const trainingService = {
  async generate(): Promise<TrainingPlan> {
    const { data } = await api.post<TrainingPlan>("/training-plans/generate");
    return data;
  },

  async current(): Promise<TrainingPlan> {
    const { data } = await api.get<TrainingPlan>("/training-plans/current");
    return data;
  },

  async get(planId: string): Promise<TrainingPlan> {
    const { data } = await api.get<TrainingPlan>(`/training-plans/${planId}`);
    return data;
  },

  async weeks(planId: string) {
    const { data } = await api.get<TrainingPlan["weeks"]>(`/training-plans/${planId}/weeks`);
    return data;
  },

  async upcoming(days = 14): Promise<Workout[]> {
    const { data } = await api.get<Workout[]>("/workouts/upcoming", { params: { days } });
    return data;
  },

  async workout(workoutId: string): Promise<Workout> {
    const { data } = await api.get<Workout>(`/workouts/${workoutId}`);
    return data;
  },
};
