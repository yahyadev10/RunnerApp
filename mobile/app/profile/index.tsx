import { useEffect, useState } from "react";
import { Alert, StyleSheet, Switch, View } from "react-native";
import AsyncStorage from "@react-native-async-storage/async-storage";
import { useQuery } from "@tanstack/react-query";
import { useRouter } from "expo-router";
import {
  Avatar,
  Button,
  Card,
  Divider,
  IconButton,
  Text,
  useTheme,
} from "react-native-paper";

import { Screen } from "@/components/layout/Screen";
import { API_URL } from "@/constants/config";
import { DAY_OPTIONS, OBJECTIVE_OPTIONS } from "@/features/onboarding/catalog";
import { notificationService } from "@/services/notification-service";
import { trainingService } from "@/services/training-service";
import { useAuthStore } from "@/stores/auth-store";
import { useOnboardingStore } from "@/stores/onboarding-store";
import { radius, spacing } from "@/theme";
import { formatDate, getInitials } from "@/utils/format";

const REMINDER_KEY = "pacepilot.reminders.enabled";

export default function ProfileScreen() {
  const theme = useTheme();
  const router = useRouter();
  const user = useAuthStore((state) => state.user);
  const profile = useOnboardingStore((state) => state.data);
  const logout = useAuthStore((state) => state.logout);
  const [signingOut, setSigningOut] = useState(false);
  const [remindersEnabled, setRemindersEnabled] = useState(false);
  const [reminderBusy, setReminderBusy] = useState(false);
  const planQuery = useQuery({
    queryKey: ["training-plan", "current"],
    queryFn: trainingService.current,
    retry: false,
  });

  useEffect(() => {
    void AsyncStorage.getItem(REMINDER_KEY)
      .then((value) => setRemindersEnabled(value === "true"))
      .catch(() => undefined);
  }, []);

  const displayName = user?.fullName ?? "Runner";
  const objectiveLabels = profile.objectives
    .map((value) => OBJECTIVE_OPTIONS.find((option) => option.value === value)?.label)
    .filter((label): label is string => Boolean(label));
  const dayLabels = profile.preferredTrainingDays
    .map((value) => DAY_OPTIONS.find((option) => option.value === value)?.label)
    .filter((label): label is string => Boolean(label));

  async function onLogout() {
    if (signingOut) {
      return;
    }
    setSigningOut(true);
    await logout();
  }

  async function toggleReminders(enabled: boolean) {
    if (reminderBusy) {
      return;
    }
    if (enabled && !notificationService.supported) {
      Alert.alert(
        "Mobile app required",
        "Workout reminders are available in the iOS and Android app, not the web preview.",
      );
      return;
    }
    if (enabled && !planQuery.data) {
      Alert.alert(
        "Training plan required",
        "Generate a training plan before enabling workout reminders.",
      );
      return;
    }

    setReminderBusy(true);
    try {
      if (enabled && planQuery.data) {
        const scheduled = await notificationService.schedulePlanReminders(planQuery.data);
        if (scheduled === 0) {
          Alert.alert(
            "No reminders scheduled",
            "Allow notifications and make sure planned sessions fall within the next 14 days.",
          );
          return;
        }
        setRemindersEnabled(true);
        await AsyncStorage.setItem(REMINDER_KEY, "true");
        Alert.alert(
          "Reminders enabled",
          `${scheduled} local workout reminder${scheduled === 1 ? "" : "s"} scheduled for 08:00 on training days.`,
        );
      } else {
        await notificationService.cancelPlanReminders();
        setRemindersEnabled(false);
        await AsyncStorage.setItem(REMINDER_KEY, "false");
      }
    } catch {
      Alert.alert(
        "Reminder unavailable",
        "PacePilot could not update local notifications on this device.",
      );
    } finally {
      setReminderBusy(false);
    }
  }

  function goBack() {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/");
    }
  }

  return (
    <Screen>
      <View style={styles.headerRow}>
        <IconButton icon="arrow-left" onPress={goBack} accessibilityLabel="Go back" />
        <Text variant="titleLarge" style={styles.headerTitle}>
          Profile
        </Text>
        <View style={styles.headerSpacer} />
      </View>

      <View style={styles.identity}>
        <Avatar.Text
          size={76}
          label={getInitials(displayName)}
          style={{ backgroundColor: theme.colors.primaryContainer }}
          color={theme.colors.onPrimaryContainer}
        />
        <Text variant="headlineSmall" style={styles.name}>
          {displayName}
        </Text>
        <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
          {user?.email ?? "No email available"}
        </Text>
      </View>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Row label="Role" value={user?.role ?? "—"} />
          <Divider />
          <Row
            label="Member since"
            value={user?.createdAt ? formatDate(user.createdAt) : "—"}
          />
          <Divider />
          <Row
            label="Preferred language"
            value={profile.preferredLanguage === "fr" ? "Français" : "English"}
          />
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            RUNNER PROFILE
          </Text>
          <Row
            label="Experience"
            value={
              profile.experienceLevel
                ? profile.experienceLevel.charAt(0) +
                  profile.experienceLevel.slice(1).toLowerCase()
                : "—"
            }
          />
          <Divider />
          <Row
            label="Goals"
            value={objectiveLabels.length > 0 ? objectiveLabels.join(", ") : "—"}
          />
          <Divider />
          <Row
            label="Training days"
            value={
              dayLabels.length > 0
                ? `${dayLabels.join(", ")} (${profile.trainingDaysPerWeek ?? dayLabels.length}/week)`
                : "—"
            }
          />
          <Divider />
          <Row
            label="Recovery"
            value={
              profile.recoveryStatus
                ? profile.recoveryStatus.charAt(0) +
                  profile.recoveryStatus.slice(1).toLowerCase()
                : "—"
            }
          />
          <Divider />
          <Row label="Time zone" value={profile.timeZone || "—"} />
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            WORKOUT REMINDERS
          </Text>
          <View style={styles.row}>
            <View style={styles.reminderText}>
              <Text variant="titleSmall">Training day reminder</Text>
              <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
                A local 08:00 reminder on planned session days. No push server or fabricated
                schedule.
              </Text>
            </View>
            <Switch
              value={remindersEnabled}
              onValueChange={(value) => void toggleReminders(value)}
              disabled={reminderBusy || !notificationService.supported}
            />
          </View>
          {!notificationService.supported ? (
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              Available in the iOS and Android app.
            </Text>
          ) : planQuery.isError ? (
            <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
              Generate a training plan to schedule reminders.
            </Text>
          ) : null}
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            API CONNECTION
          </Text>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            {API_URL}
          </Text>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            Configured through EXPO_PUBLIC_API_URL. On a physical phone this must be your
            computer&apos;s LAN IP, not localhost.
          </Text>
        </Card.Content>
      </Card>

      <Card mode="elevated" style={styles.card}>
        <Card.Content style={styles.cardContent}>
          <Text variant="labelMedium" style={styles.eyebrow}>
            PROFILE STATUS
          </Text>
          <Text variant="bodySmall" style={{ color: theme.colors.onSurfaceVariant }}>
            Your onboarding profile, training plan, workouts and coaching history are
            persisted in PostgreSQL and isolated to your account.
          </Text>
        </Card.Content>
      </Card>

      <Button
        mode="contained"
        icon="logout"
        onPress={() => void onLogout()}
        loading={signingOut}
        disabled={signingOut}
        buttonColor={theme.colors.error}
        textColor={theme.colors.onError}
        contentStyle={styles.logoutContent}
        style={styles.logout}
      >
        Sign out
      </Button>
    </Screen>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  const theme = useTheme();
  return (
    <View style={styles.row}>
      <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
        {label}
      </Text>
      <Text variant="bodyMedium" style={styles.rowValue}>
        {value}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  headerRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  headerTitle: {
    fontWeight: "700",
  },
  headerSpacer: {
    width: 48,
  },
  identity: {
    alignItems: "center",
    gap: spacing.xs,
    paddingVertical: spacing.md,
  },
  name: {
    fontWeight: "800",
    marginTop: spacing.sm,
  },
  card: {
    borderRadius: radius.md,
  },
  cardContent: {
    gap: spacing.sm,
  },
  row: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: spacing.md,
    paddingVertical: spacing.xs,
  },
  rowValue: {
    flexShrink: 1,
    textAlign: "right",
    fontWeight: "600",
  },
  reminderText: {
    flex: 1,
    gap: 2,
  },
  eyebrow: {
    letterSpacing: 1.4,
  },
  logout: {
    borderRadius: 14,
    marginTop: spacing.sm,
  },
  logoutContent: {
    height: 52,
  },
});
