import { MD3DarkTheme, MD3LightTheme, MD3Theme } from "react-native-paper";

export const spacing = {
  xs: 4,
  sm: 8,
  md: 16,
  lg: 24,
  xl: 32,
  xxl: 48,
} as const;

export const radius = {
  sm: 10,
  md: 16,
  lg: 24,
  pill: 999,
} as const;

export const brandColors = {
  green: "#0E9F6E",
  greenDeep: "#075E43",
  mint: "#5CF2B4",
  orange: "#FF7A59",
  night: "#060A0E",
  slate: "#101820",
} as const;

export function authGradient(dark: boolean): [string, string] {
  return dark ? ["#0C2018", brandColors.night] : [brandColors.green, "#075E43"];
}

export function heroGradient(dark: boolean): [string, string] {
  return dark ? ["#0E2A20", "#0B151C"] : ["#0E9F6E", "#0A6B4B"];
}

export function buildTheme(dark: boolean): MD3Theme {
  const base = dark ? MD3DarkTheme : MD3LightTheme;

  return {
    ...base,
    roundness: 18,
    colors: {
      ...base.colors,
      primary: dark ? brandColors.mint : brandColors.green,
      onPrimary: dark ? "#042018" : "#FFFFFF",
      primaryContainer: dark ? "#0C3B2D" : "#D3F5E7",
      onPrimaryContainer: dark ? "#A9F5D3" : "#052E22",
      secondary: brandColors.orange,
      onSecondary: "#FFFFFF",
      secondaryContainer: dark ? "#4A241B" : "#FFE1D8",
      onSecondaryContainer: dark ? "#FFD5C8" : "#3B150C",
      tertiary: dark ? "#8AB4FF" : "#2F6FED",
      background: dark ? "#060A0E" : "#F4F7F5",
      onBackground: dark ? "#E7F0EC" : "#10201A",
      surface: dark ? "#0E151B" : "#FFFFFF",
      onSurface: dark ? "#E7F0EC" : "#10201A",
      surfaceVariant: dark ? "#162028" : "#E7EEEA",
      onSurfaceVariant: dark ? "#A5B6AF" : "#42544D",
      outline: dark ? "#34433D" : "#C3CFC9",
      outlineVariant: dark ? "#22302A" : "#DCE5E0",
      error: "#E5484D",
      onError: "#FFFFFF",
      elevation: {
        ...base.colors.elevation,
        level0: dark ? "#060A0E" : "#F4F7F5",
        level1: dark ? "#0C1319" : "#FFFFFF",
        level2: dark ? "#0F181F" : "#FFFFFF",
        level3: dark ? "#121D24" : "#FFFFFF",
        level4: dark ? "#141F27" : "#FFFFFF",
        level5: dark ? "#16222A" : "#FFFFFF",
      },
    },
  };
}
