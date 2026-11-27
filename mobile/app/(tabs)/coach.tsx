import { useRef, useState } from "react";
import {
  FlatList,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  StyleSheet,
  View,
} from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  ActivityIndicator,
  Button,
  Card,
  IconButton,
  Modal,
  Portal,
  Text,
  TextInput,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import { coachService } from "@/services/coach-service";
import { getErrorMessage } from "@/services/http-error";
import { radius, spacing } from "@/theme";
import type {
  CoachChatResponse,
  CoachConversation,
  CoachLanguage,
  CoachMessage,
} from "@/types/coach";

const SUGGESTIONS = [
  "How is my training going?",
  "What should I focus on this week?",
  "Review my latest run",
  "Am I recovering well?",
];

export default function CoachScreen() {
  const theme = useTheme();
  const queryClient = useQueryClient();
  const listRef = useRef<FlatList<CoachMessage>>(null);
  const [draft, setDraft] = useState("");
  const [messages, setMessages] = useState<CoachMessage[]>([]);
  const [conversationId, setConversationId] = useState<string | undefined>();
  const [conversationTitle, setConversationTitle] = useState("New conversation");
  const [language, setLanguage] = useState<CoachLanguage>("en");
  const [historyOpen, setHistoryOpen] = useState(false);
  const [failedMessage, setFailedMessage] = useState<string | null>(null);

  const statusQuery = useQuery({
    queryKey: ["coach", "status"],
    queryFn: coachService.status,
    retry: false,
  });

  const configured = statusQuery.data?.configured ?? false;

  const historyQuery = useQuery({
    queryKey: ["coach", "conversations"],
    queryFn: () => coachService.conversations(20),
    enabled: configured,
    retry: false,
  });

  const chatMutation = useMutation({
    mutationFn: (message: string) =>
      coachService.chat({ message, conversationId, language }),
    onSuccess: (response: CoachChatResponse) => {
      setConversationId(response.conversationId);
      setConversationTitle(response.title);
      setFailedMessage(null);
      setMessages((current) => [
        ...current,
        {
          id: response.messageId,
          role: "ASSISTANT",
          content: response.content,
          createdAt: response.createdAt,
        },
      ]);
      void queryClient.invalidateQueries({ queryKey: ["coach", "conversations"] });
    },
    onError: (_error, message) => {
      setFailedMessage(message);
    },
  });

  function submit(text: string) {
    const message = text.trim();
    if (!message || chatMutation.isPending) {
      return;
    }
    setDraft("");
    setFailedMessage(null);
    setMessages((current) => [
      ...current,
      {
        id: `local-${Date.now()}`,
        role: "USER",
        content: message,
        createdAt: new Date().toISOString(),
      },
    ]);
    chatMutation.mutate(message);
  }

  function retry() {
    if (!failedMessage || chatMutation.isPending) {
      return;
    }
    setFailedMessage(null);
    chatMutation.mutate(failedMessage);
  }

  function startNewChat() {
    setConversationId(undefined);
    setConversationTitle("New conversation");
    setMessages([]);
    setDraft("");
    setFailedMessage(null);
    setHistoryOpen(false);
  }

  function openConversation(conversation: CoachConversation) {
    setConversationId(conversation.id);
    setConversationTitle(conversation.title ?? "Conversation");
    setLanguage(conversation.language);
    setMessages(conversation.messages);
    setFailedMessage(null);
    setHistoryOpen(false);
  }

  function openHistory() {
    setHistoryOpen(true);
    void historyQuery.refetch();
  }

  return (
    <Screen scroll={false} contentContainerStyle={styles.screen}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === "ios" ? "padding" : undefined}
      >
        <View style={styles.header}>
          <View style={styles.headerText}>
            <Text variant="headlineSmall">AI running coach</Text>
            <Text
              variant="bodySmall"
              style={{ color: theme.colors.onSurfaceVariant }}
              numberOfLines={1}
            >
              {conversationTitle}
            </Text>
          </View>
          <IconButton
            icon="history"
            mode="contained-tonal"
            accessibilityLabel="Conversation history"
            onPress={openHistory}
            disabled={!configured}
          />
          <IconButton
            icon="create-outline"
            mode="contained-tonal"
            accessibilityLabel="New conversation"
            onPress={startNewChat}
          />
        </View>

        {statusQuery.isPending ? (
          <View style={styles.center}>
            <ActivityIndicator size="large" />
            <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
              Checking coach availability…
            </Text>
          </View>
        ) : null}

        {statusQuery.isError ? (
          <Card mode="elevated" style={styles.card}>
            <Card.Content style={styles.cardContent}>
              <Text variant="titleMedium">Unable to reach the coach</Text>
              <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
                {getErrorMessage(statusQuery.error, "The coach API is unreachable.")}
              </Text>
              <Button mode="contained" onPress={() => void statusQuery.refetch()}>
                Retry
              </Button>
            </Card.Content>
          </Card>
        ) : null}

        {statusQuery.isSuccess && !configured ? (
          <View style={styles.flex}>
            <Card mode="elevated" style={styles.card}>
              <Card.Content style={styles.cardContent}>
                <View style={styles.configIcon}>
                  <Ionicons name="key-outline" size={24} color={theme.colors.primary} />
                </View>
                <Text variant="titleMedium">Coach setup required</Text>
                <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
                  {statusQuery.data.message}
                </Text>
                <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                  Start the local Ollama service, then restart the backend. The open-source
                  model runs on your machine and no API key is required.
                </Text>
              </Card.Content>
            </Card>
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              Your plan, workouts, recovery and performance stay fully available without the
              AI coach.
            </Text>
          </View>
        ) : null}

        {configured ? (
          <View style={styles.flex}>
            <View style={styles.toolbar}>
              <View style={styles.languageGroup}>
                <Button
                  compact
                  mode={language === "en" ? "contained" : "outlined"}
                  onPress={() => setLanguage("en")}
                  style={styles.languageButton}
                >
                  EN
                </Button>
                <Button
                  compact
                  mode={language === "fr" ? "contained" : "outlined"}
                  onPress={() => setLanguage("fr")}
                  style={styles.languageButton}
                >
                  FR
                </Button>
              </View>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                {statusQuery.data?.model}
              </Text>
            </View>

            <FlatList
              ref={listRef}
              data={messages}
              keyExtractor={(item) => item.id}
              style={styles.flex}
              contentContainerStyle={styles.messages}
              keyboardShouldPersistTaps="handled"
              onContentSizeChange={() =>
                listRef.current?.scrollToEnd({ animated: true })
              }
              renderItem={({ item }) => <MessageBubble message={item} />}
              ListEmptyComponent={
                <View style={styles.empty}>
                  <View style={styles.coachMark}>
                    <Ionicons
                      name="chatbubbles-outline"
                      size={30}
                      color={theme.colors.primary}
                    />
                  </View>
                  <Text variant="titleMedium">Ask about your real training</Text>
                  <Text
                    variant="bodyMedium"
                    style={[styles.centerText, { color: theme.colors.onSurfaceVariant }]}
                  >
                    The coach reads your profile, plan, completed workouts, recovery feedback
                    and performance trends through backend tools.
                  </Text>
                  <View style={styles.suggestions}>
                    {SUGGESTIONS.map((suggestion) => (
                      <Pressable
                        key={suggestion}
                        accessibilityRole="button"
                        onPress={() => setDraft(suggestion)}
                        style={[
                          styles.suggestion,
                          {
                            borderColor: theme.colors.outlineVariant,
                            backgroundColor: theme.colors.surface,
                          },
                        ]}
                      >
                        <Text variant="bodySmall">{suggestion}</Text>
                      </Pressable>
                    ))}
                  </View>
                </View>
              }
              ListFooterComponent={
                chatMutation.isPending ? (
                  <View style={styles.thinking}>
                    <ActivityIndicator size="small" />
                    <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                      Coach is checking your training data. Local CPU replies can take up to a minute.
                    </Text>
                  </View>
                ) : null
              }
            />

            {chatMutation.isError ? (
              <View
                style={[
                  styles.errorBanner,
                  { backgroundColor: theme.colors.errorContainer },
                ]}
              >
                <Ionicons name="warning-outline" size={18} color={theme.colors.error} />
                <Text
                  variant="bodySmall"
                  style={[styles.errorText, { color: theme.colors.onErrorContainer }]}
                >
                  {getErrorMessage(chatMutation.error, "The coach could not answer.")}
                </Text>
                <Button compact mode="text" onPress={retry}>
                  Retry
                </Button>
              </View>
            ) : null}

            <View
              style={[
                styles.composer,
                {
                  borderColor: theme.colors.outlineVariant,
                  backgroundColor: theme.colors.surface,
                },
              ]}
            >
              <TextInput
                mode="flat"
                value={draft}
                onChangeText={setDraft}
                placeholder={
                  language === "fr" ? "Posez votre question…" : "Ask your coach…"
                }
                multiline
                maxLength={4000}
                style={styles.input}
                underlineColor="transparent"
                activeUnderlineColor="transparent"
                disabled={chatMutation.isPending}
              />
              <IconButton
                icon="send"
                mode="contained"
                accessibilityLabel="Send message"
                disabled={!draft.trim() || chatMutation.isPending}
                onPress={() => submit(draft)}
              />
            </View>
            <Text
              variant="bodySmall"
              style={[styles.disclaimer, { color: theme.colors.onSurfaceVariant }]}
            >
              Coaching guidance, not medical advice. Persistent pain needs professional care.
            </Text>
          </View>
        ) : null}
      </KeyboardAvoidingView>

      <Portal>
        <Modal
          visible={historyOpen}
          onDismiss={() => setHistoryOpen(false)}
          contentContainerStyle={[
            styles.modal,
            { backgroundColor: theme.colors.surface },
          ]}
        >
          <View style={styles.modalHeader}>
            <Text variant="titleLarge">Conversations</Text>
            <IconButton
              icon="close"
              accessibilityLabel="Close history"
              onPress={() => setHistoryOpen(false)}
            />
          </View>
          {historyQuery.isPending ? (
            <View style={styles.center}>
              <ActivityIndicator />
            </View>
          ) : historyQuery.isError ? (
            <Text variant="bodyMedium" style={{ color: theme.colors.error }}>
              {getErrorMessage(historyQuery.error, "Could not load conversations.")}
            </Text>
          ) : (
            <FlatList
              data={historyQuery.data ?? []}
              keyExtractor={(item) => item.id}
              style={styles.historyList}
              ListEmptyComponent={
                <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
                  No conversations yet.
                </Text>
              }
              renderItem={({ item }) => (
                <Pressable
                  accessibilityRole="button"
                  onPress={() => openConversation(item)}
                  style={({ pressed }) => [
                    styles.historyItem,
                    {
                      borderColor:
                        item.id === conversationId
                          ? theme.colors.primary
                          : theme.colors.outlineVariant,
                      backgroundColor: pressed
                        ? theme.colors.surfaceVariant
                        : theme.colors.surface,
                    },
                  ]}
                >
                  <View style={styles.historyText}>
                    <Text variant="titleSmall" numberOfLines={2}>
                      {item.title ?? "Conversation"}
                    </Text>
                    <Text
                      variant="bodySmall"
                      style={{ color: theme.colors.onSurfaceVariant }}
                    >
                      {formatConversationDate(item.updatedAt)} · {item.messages.length} messages
                    </Text>
                  </View>
                  <Ionicons
                    name="chevron-forward"
                    size={18}
                    color={theme.colors.onSurfaceVariant}
                  />
                </Pressable>
              )}
            />
          )}
          <Button mode="contained-tonal" icon="plus" onPress={startNewChat}>
            New conversation
          </Button>
        </Modal>
      </Portal>
    </Screen>
  );
}

function MessageBubble({ message }: { message: CoachMessage }) {
  const theme = useTheme();
  const fromUser = message.role === "USER";

  return (
    <View style={[styles.bubbleRow, fromUser ? styles.bubbleRowUser : null]}>
      {!fromUser ? (
        <View style={[styles.avatar, { backgroundColor: theme.colors.primaryContainer }]}>
          <Ionicons name="sparkles" size={15} color={theme.colors.onPrimaryContainer} />
        </View>
      ) : null}
      <View
        style={[
          styles.bubble,
          fromUser
            ? { backgroundColor: theme.colors.primary }
            : { backgroundColor: theme.colors.surfaceVariant },
        ]}
      >
        <Text
          variant="bodyMedium"
          style={{ color: fromUser ? theme.colors.onPrimary : theme.colors.onSurface }}
        >
          {message.content}
        </Text>
        <Text
          variant="labelSmall"
          style={[
            styles.messageTime,
            {
              color: fromUser
                ? theme.colors.onPrimary
                : theme.colors.onSurfaceVariant,
            },
          ]}
        >
          {formatMessageTime(message.createdAt)}
        </Text>
      </View>
    </View>
  );
}

function formatMessageTime(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return "";
  }
  return date.toLocaleTimeString(undefined, {
    hour: "2-digit",
    minute: "2-digit",
  });
}

function formatConversationDate(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return "—";
  }
  return date.toLocaleDateString(undefined, {
    month: "short",
    day: "numeric",
  });
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    paddingHorizontal: 0,
    paddingTop: 0,
    paddingBottom: 0,
    gap: 0,
  },
  flex: {
    flex: 1,
  },
  header: {
    flexDirection: "row",
    alignItems: "center",
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.md,
    gap: spacing.xs,
  },
  headerText: {
    flex: 1,
    gap: 2,
  },
  center: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: spacing.md,
    padding: spacing.lg,
  },
  centerText: {
    textAlign: "center",
  },
  card: {
    margin: spacing.lg,
    borderRadius: radius.md,
  },
  cardContent: {
    gap: spacing.md,
  },
  configIcon: {
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#0E9F6E1A",
  },
  toolbar: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.sm,
  },
  languageGroup: {
    flexDirection: "row",
    gap: spacing.xs,
  },
  languageButton: {
    minWidth: 54,
  },
  messages: {
    flexGrow: 1,
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.sm,
    gap: spacing.sm,
  },
  empty: {
    flex: 1,
    paddingVertical: spacing.xl,
    gap: spacing.md,
    alignItems: "center",
    justifyContent: "center",
  },
  coachMark: {
    width: 64,
    height: 64,
    borderRadius: 32,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#0E9F6E1A",
  },
  suggestions: {
    flexDirection: "row",
    flexWrap: "wrap",
    justifyContent: "center",
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  suggestion: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  bubbleRow: {
    flexDirection: "row",
    alignItems: "flex-end",
    gap: spacing.sm,
    maxWidth: "100%",
  },
  bubbleRowUser: {
    justifyContent: "flex-end",
  },
  avatar: {
    width: 28,
    height: 28,
    borderRadius: 14,
    alignItems: "center",
    justifyContent: "center",
  },
  bubble: {
    maxWidth: "82%",
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    gap: 4,
  },
  messageTime: {
    alignSelf: "flex-end",
    opacity: 0.7,
  },
  thinking: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    paddingVertical: spacing.sm,
  },
  errorBanner: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    marginHorizontal: spacing.lg,
    marginBottom: spacing.sm,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
    borderRadius: radius.sm,
  },
  errorText: {
    flex: 1,
  },
  composer: {
    flexDirection: "row",
    alignItems: "flex-end",
    marginHorizontal: spacing.lg,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingLeft: spacing.sm,
    paddingRight: spacing.xs,
    paddingVertical: spacing.xs,
  },
  input: {
    flex: 1,
    backgroundColor: "transparent",
    maxHeight: 120,
  },
  disclaimer: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.xs,
    paddingBottom: spacing.sm,
    textAlign: "center",
  },
  modal: {
    margin: spacing.lg,
    borderRadius: radius.lg,
    padding: spacing.lg,
    maxHeight: "80%",
    gap: spacing.md,
  },
  modalHeader: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  historyList: {
    flexGrow: 0,
  },
  historyItem: {
    flexDirection: "row",
    alignItems: "center",
    gap: spacing.sm,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    marginBottom: spacing.sm,
  },
  historyText: {
    flex: 1,
    gap: 2,
  },
});
