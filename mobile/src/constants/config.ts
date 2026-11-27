import { Platform } from "react-native";

const defaultApiUrl =
  Platform.OS === "android" ? "http://10.0.2.2:8080/api" : "http://localhost:8080/api";

export const API_URL = (process.env.EXPO_PUBLIC_API_URL ?? defaultApiUrl).replace(/\/+$/, "");

export const APP_NAME = "PacePilot AI";

export const SECURE_STORE_KEYS = {
  accessToken: "pacepilot.accessToken",
  refreshToken: "pacepilot.refreshToken",
} as const;
