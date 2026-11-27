export type CoachLanguage = "en" | "fr";

export type CoachRole = "USER" | "ASSISTANT" | "TOOL" | "SYSTEM";

export interface CoachStatus {
  configured: boolean;
  model: string;
  message: string;
}

export interface CoachMessage {
  id: string;
  role: CoachRole;
  content: string;
  createdAt: string;
}

export interface CoachConversation {
  id: string;
  title: string | null;
  language: CoachLanguage;
  createdAt: string;
  updatedAt: string;
  messages: CoachMessage[];
}

export interface CoachChatRequest {
  message: string;
  conversationId?: string;
  language: CoachLanguage;
}

export interface CoachChatResponse {
  conversationId: string;
  title: string;
  language: CoachLanguage;
  messageId: string;
  content: string;
  createdAt: string;
}
