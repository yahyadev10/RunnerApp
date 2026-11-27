import { Platform } from "react-native";
import * as SecureStore from "expo-secure-store";

import { SECURE_STORE_KEYS } from "@/constants/config";

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
}

let accessToken: string | null = null;
let refreshToken: string | null = null;

async function readItem(key: string): Promise<string | null> {
  if (Platform.OS === "web") {
    try {
      return globalThis.localStorage?.getItem(key) ?? null;
    } catch {
      return null;
    }
  }
  return SecureStore.getItemAsync(key);
}

async function writeItem(key: string, value: string): Promise<void> {
  if (Platform.OS === "web") {
    try {
      globalThis.localStorage?.setItem(key, value);
    } catch {
      return;
    }
    return;
  }
  await SecureStore.setItemAsync(key, value);
}

async function removeItem(key: string): Promise<void> {
  if (Platform.OS === "web") {
    try {
      globalThis.localStorage?.removeItem(key);
    } catch {
      return;
    }
    return;
  }
  await SecureStore.deleteItemAsync(key);
}

export async function loadTokens(): Promise<TokenPair | null> {
  const [storedAccessToken, storedRefreshToken] = await Promise.all([
    readItem(SECURE_STORE_KEYS.accessToken),
    readItem(SECURE_STORE_KEYS.refreshToken),
  ]);

  accessToken = storedAccessToken;
  refreshToken = storedRefreshToken;

  if (!storedAccessToken || !storedRefreshToken) {
    return null;
  }

  return { accessToken: storedAccessToken, refreshToken: storedRefreshToken };
}

export function getAccessToken(): string | null {
  return accessToken;
}

export function getRefreshToken(): string | null {
  return refreshToken;
}

export async function saveTokens(tokens: TokenPair): Promise<void> {
  accessToken = tokens.accessToken;
  refreshToken = tokens.refreshToken;

  await Promise.all([
    writeItem(SECURE_STORE_KEYS.accessToken, tokens.accessToken),
    writeItem(SECURE_STORE_KEYS.refreshToken, tokens.refreshToken),
  ]);
}

export async function clearTokens(): Promise<void> {
  accessToken = null;
  refreshToken = null;

  await Promise.all([
    removeItem(SECURE_STORE_KEYS.accessToken),
    removeItem(SECURE_STORE_KEYS.refreshToken),
  ]);
}
