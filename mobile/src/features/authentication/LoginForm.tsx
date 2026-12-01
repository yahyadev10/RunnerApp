import { tr } from "@/i18n";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { useRouter } from "expo-router";
import { Button, HelperText, Text, TextInput, useTheme } from "react-native-paper";

import { getErrorMessage } from "@/services/http-error";
import { useAuthStore } from "@/stores/auth-store";
import { spacing } from "@/theme";

import { validateEmail } from "./validation";

export function LoginForm() {
  const theme = useTheme();
  const router = useRouter();
  const login = useAuthStore((state) => state.login);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [emailError, setEmailError] = useState<string | null>(null);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function onSubmit() {
    const nextEmailError = validateEmail(email);
    const nextPasswordError = password ? null : tr("Password is required.");
    setEmailError(nextEmailError);
    setPasswordError(nextPasswordError);
    setFormError(null);

    if (nextEmailError || nextPasswordError) {
      return;
    }

    setSubmitting(true);
    try {
      await login({ email: email.trim(), password });
    } catch (error) {
      setFormError(getErrorMessage(error, tr("Unable to sign in.")));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <View style={styles.container}>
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
        error={Boolean(emailError)}
        left={<TextInput.Icon icon="email-outline" />}
        disabled={submitting}
      />
      {emailError ? <HelperText type="error">{emailError}</HelperText> : null}

      <TextInput
        label={tr("Password")}
        mode="outlined"
        value={password}
        onChangeText={setPassword}
        secureTextEntry={!showPassword}
        autoCapitalize="none"
        autoComplete="password"
        textContentType="password"
        error={Boolean(passwordError)}
        left={<TextInput.Icon icon="lock-outline" />}
        right={
          <TextInput.Icon
            icon={showPassword ? "eye-off-outline" : "eye-outline"}
            onPress={() => setShowPassword((current) => !current)}
          />
        }
        disabled={submitting}
      />
      {passwordError ? <HelperText type="error">{passwordError}</HelperText> : null}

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
        {tr("Sign in")}
      </Button>

      <View style={styles.footerRow}>
        <Text variant="bodyMedium" style={{ color: theme.colors.onSurfaceVariant }}>
          {tr("New to PacePilot?")}
        </Text>
        <Button compact mode="text" onPress={() => router.push("/register")} disabled={submitting}>
          {tr("Create account")}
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
