import axios, { AxiosError, InternalAxiosRequestConfig } from "axios";

import { API_URL } from "@/constants/config";
import type { AuthResponse } from "@/types/auth";

import { notifySessionExpired } from "./session-events";
import {
  clearTokens,
  getAccessToken,
  getRefreshToken,
  saveTokens,
} from "./token-manager";

type RetryableRequestConfig = InternalAxiosRequestConfig & { _retry?: boolean };

export const api = axios.create({
  baseURL: API_URL,
  timeout: 15000,
  headers: {
    "Content-Type": "application/json",
    Accept: "application/json",
  },
});

api.interceptors.request.use((config) => {
  const token = getAccessToken();
  if (token) {
    config.headers.set("Authorization", `Bearer ${token}`);
  }
  return config;
});

let refreshPromise: Promise<string> | null = null;

async function refreshAccessToken(): Promise<string> {
  const token = getRefreshToken();
  if (!token) {
    throw new Error("No refresh token available");
  }

  const { data } = await axios.post<AuthResponse>(
    `${API_URL}/auth/refresh`,
    { refreshToken: token },
    { timeout: 15000, headers: { "Content-Type": "application/json" } },
  );

  await saveTokens({ accessToken: data.accessToken, refreshToken: data.refreshToken });
  return data.accessToken;
}

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetryableRequestConfig | undefined;
    const isAuthEndpoint = original?.url?.includes("/auth/") ?? false;

    if (error.response?.status === 401 && original && !original._retry && !isAuthEndpoint) {
      original._retry = true;

      try {
        refreshPromise = refreshPromise ?? refreshAccessToken().finally(() => {
          refreshPromise = null;
        });
        const newAccessToken = await refreshPromise;
        original.headers.set("Authorization", `Bearer ${newAccessToken}`);
        return api(original);
      } catch (refreshError) {
        await clearTokens().catch(() => undefined);
        notifySessionExpired();
        return Promise.reject(error);
      }
    }

    return Promise.reject(error);
  },
);
