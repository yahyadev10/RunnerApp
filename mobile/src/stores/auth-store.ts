import { create } from "zustand";

import { authService } from "@/services/auth-service";
import { setSessionExpiredListener } from "@/services/session-events";
import {
  clearTokens,
  getRefreshToken,
  loadTokens,
  saveTokens,
} from "@/services/token-manager";
import type {
  AuthResponse,
  AuthUser,
  LoginPayload,
  RegisterPayload,
} from "@/types/auth";

export type AuthStatus = "loading" | "authenticated" | "unauthenticated";

interface AuthState {
  status: AuthStatus;
  user: AuthUser | null;
  hydrate: () => Promise<void>;
  refreshUser: () => Promise<void>;
  login: (payload: LoginPayload) => Promise<void>;
  register: (payload: RegisterPayload) => Promise<void>;
  logout: () => Promise<void>;
}

export const useAuthStore = create<AuthState>((set) => {
  async function applySession(response: AuthResponse): Promise<void> {
    await saveTokens({
      accessToken: response.accessToken,
      refreshToken: response.refreshToken,
    });
    set({ status: "authenticated", user: response.user });
  }

  return {
    status: "loading",
    user: null,

    async hydrate() {
      set({ status: "loading" });
      try {
        const tokens = await loadTokens();
        if (!tokens) {
          set({ status: "unauthenticated", user: null });
          return;
        }

        const user = await authService.me();
        set({ status: "authenticated", user });
      } catch {
        await clearTokens().catch(() => undefined);
        set({ status: "unauthenticated", user: null });
      }
    },

    async refreshUser() {
      const user = await authService.me();
      set({ user });
    },

    async login(payload) {
      const response = await authService.login(payload);
      await applySession(response);
    },

    async register(payload) {
      const response = await authService.register(payload);
      await applySession(response);
    },

    async logout() {
      const refreshToken = getRefreshToken();
      if (refreshToken) {
        await authService.logout(refreshToken).catch(() => undefined);
      }
      await clearTokens().catch(() => undefined);
      set({ status: "unauthenticated", user: null });
    },
  };
});

setSessionExpiredListener(() => {
  useAuthStore.setState({ status: "unauthenticated", user: null });
});
