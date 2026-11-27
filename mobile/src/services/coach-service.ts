import type {
  CoachChatRequest,
  CoachChatResponse,
  CoachConversation,
  CoachStatus,
} from "@/types/coach";

import { api } from "./api";

export const coachService = {
  async status(): Promise<CoachStatus> {
    const { data } = await api.get<CoachStatus>("/coach/status");
    return data;
  },

  async conversations(limit = 20): Promise<CoachConversation[]> {
    const { data } = await api.get<CoachConversation[]>("/coach/conversations", {
      params: { limit },
    });
    return data;
  },

  async conversation(conversationId: string): Promise<CoachConversation> {
    const { data } = await api.get<CoachConversation>(
      `/coach/conversations/${conversationId}`,
    );
    return data;
  },

  async chat(request: CoachChatRequest): Promise<CoachChatResponse> {
    const { data } = await api.post<CoachChatResponse>("/coach/chat", request, {
      timeout: 180000,
    });
    return data;
  },
};
