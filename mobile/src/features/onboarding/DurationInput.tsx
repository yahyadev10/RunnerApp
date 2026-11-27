import { useEffect, useState } from "react";
import { View } from "react-native";
import { HelperText, TextInput, useTheme } from "react-native-paper";

import { formatDuration, parseDuration } from "./validation";

interface DurationInputProps {
  label: string;
  value: number | null;
  onChange: (seconds: number | null) => void;
  helper?: string;
  error?: boolean;
}

export function DurationInput({ label, value, onChange, helper, error }: DurationInputProps) {
  const theme = useTheme();
  const [text, setText] = useState(formatDuration(value));

  useEffect(() => {
    if (value !== parseDuration(text)) {
      setText(formatDuration(value));
    }
  }, [value]);

  function handleChange(next: string) {
    setText(next);
    onChange(parseDuration(next));
  }

  return (
    <View>
      <TextInput
        label={label}
        mode="outlined"
        value={text}
        onChangeText={handleChange}
        placeholder="1:45:00"
        autoCapitalize="none"
        keyboardType="numbers-and-punctuation"
        error={error}
        left={<TextInput.Icon icon="timer-outline" />}
        right={<TextInput.Affix text="h:m:s" />}
        style={{ backgroundColor: theme.colors.surface }}
      />
      {helper ? (
        <HelperText type={error ? "error" : "info"} visible>
          {helper}
        </HelperText>
      ) : null}
    </View>
  );
}
