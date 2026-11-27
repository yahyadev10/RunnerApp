import type { TrainingAdaptation } from "@/types/adaptation";

import { api } from "./api";

export const adaptationService = {
  async history(limit = 20): Promise<TrainingAdaptation[]> {
    const { data } = await api.get<TrainingAdaptation[]>("/adaptation/history", {
      params: { limit },
    });
    return data;
  },

  async analyze(): Promise<TrainingAdaptation> {
    const { data } = await api.post<TrainingAdaptation>("/adaptation/analyze");
    return data;
  },
};
