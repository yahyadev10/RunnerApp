import type {
  PerformanceRange,
  PerformanceSummary,
  PerformanceTrends,
  PersonalRecord,
} from "@/types/performance";

import { api } from "./api";

export const performanceService = {
  async summary(range: PerformanceRange): Promise<PerformanceSummary> {
    const { data } = await api.get<PerformanceSummary>("/performance/summary", {
      params: { range },
    });
    return data;
  },

  async trends(range: PerformanceRange): Promise<PerformanceTrends> {
    const { data } = await api.get<PerformanceTrends>("/performance/trends", {
      params: { range },
    });
    return data;
  },

  async personalRecords(): Promise<PersonalRecord[]> {
    const { data } = await api.get<PersonalRecord[]>("/performance/personal-records");
    return data;
  },
};
