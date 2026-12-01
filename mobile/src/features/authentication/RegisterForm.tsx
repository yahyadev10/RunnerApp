import { tr } from "@/i18n";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import { Button, HelperText, Text, TextInput, useTheme } from "react-native-paper";

import { getErrorMessage } from "@/services/http-error";
import { useAuthStore } from "@/stores/auth-store";
import { spacing } from "@/theme";

import {
  validateEmail,
  validateFullName,
  validateNewPassword,
  validatePasswordConfirmation,
} from "./validation";

export function RegisterForm() {
  const theme = useTheme();
  const router = useRouter();
  const register = useAuthStore((state) => state.register);

  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [errors, setErrors] = useState<{
    fullName?: string | null;
    email?: string | null;
    password?: string | null;
    confirmation?: string | null;
  }>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function onSubmit() {
    const nextErrors = {
      fullName: validateFullName(fullName),
      email: validateEmail(email),
      password: validateNewPassword(password),
      confirmation: validatePasswordConfirmation(password, confirmation),
    };
    setErrors(nextErrors);
    setFormError(null);

    if (Object.values(nextErrors).some(Boolean)) {
      return;
    }

    setSubmitting(true);
    try {
      await register({ fullName: fullName.trim(), email: email.trim(), password });
    } catch (error) {
      setFormError(getErrorMessage(error, tr("Unable to create your account.")));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <View style={styles.container}>
      <TextInput
        label={tr("Full name")}
        mode="outlined"
        value={fullName}
        onChangeText={setFullName}
        autoCapitalize="words"
        autoComplete="name"
        textContentType="name"
        error={Boolean(errors.fullName)}
        left={<TextInput.Icon icon="account-outline" />}
        disabled={submitting}
      />
      {errors.fullName ? <HelperText type="error">{errors.fullName}</HelperText> : null}

      <TextInput
        label={tr("Email")}
        mode="outlined"
        value={email}
        onChangeText={setEmail}
        autoCapitalize="none"
        autoCorrect={false}
        keyboardType="email-address"
        autoComplete="email"
        textContentType="emailAddress"
        error={Boolean(errors.email)}
        left={<TextInput.Icon icon="email-outline" />}
        disabled={submitting}
      />
      {errors.email ? <HelperText type="error">{errors.email}</HelperText> : null}

      <TextInput
        label={tr("Password")}
        mode="outlined"
        value={password}
        onChangeText={setPassword}
        secureTextEntry={!showPassword}
        autoCapitalize="none"
        autoComplete="password-new"
        textContentType="newPassword"
        error={Boolean(errors.password)}
        left={<TextInput.Icon icon="lock-outline" />}
        right={
          <TextInput.Icon
            icon={showPassword ? "eye-off-outline" : "eye-outline"}
            onPress={() => setShowPassword((current) => !current)}
          />
        }
        disabled={submitting}
      />
      {errors.password ? <HelperText type="error">{errors.password}</HelperText> : null}

      <TextInput
        label={tr("Confirm password")}
        mode="outlined"
        value={confirmation}
        onChangeText={setConfirmation}
        secureTextEntry={!showPassword}
        autoCapitalize="none"
        autoComplete="password-new"
        textContentType="newPassword"
        error={Boolean(errors.confirmation)}
        left={<TextInput.Icon icon="lock-check-outline" />}
        disabled={submitting}
      />
      {errors.confirmation ? (
        <HelperText type="error">{errors.confirmation}</HelperText>
      ) : null}

      {formError ? (
        <HelperText type="error" visible>
          {formError}
        </HelperText>
      ) : null}

      <Button
        mode="contained"
        onPress={() => void onSubmit()}
        loading={submitting}
        disabled={submitting}
        contentStyle={styles.buttonContent}
        style={styles.submit}
      >
        {tr("Create account")}
      </Button>

      <View style={styles.footerRow}>
        <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
          {tr("Already have an account?")}
        </Text>
        <Button compact mode="text" onPress={() => router.push("/login")} disabled={submitting}>
          {tr("Sign in")}
        </Button>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    gap: spacing.xs,
  },
  submit: {
    marginTop: spacing.sm,
    borderRadius: 14,
  },
  buttonContent: {
    height: 52,
  },
  footerRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    flexWrap: "wrap",
    marginTop: spacing.md,
  },
});
