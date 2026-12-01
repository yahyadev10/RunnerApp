import { tr } from "@/i18n";
import axios from "axios";

import type { ApiErrorBody } from "@/types/auth";

export function isNotFoundError(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 404;
}

export function getErrorMessage(
  error: unknown,
  fallback = tr("Something went wrong. Please try again."),
): string {
  if (axios.isAxiosError(error)) {
    const body = error.response?.data as ApiErrorBody | undefined;

    if (body?.fieldErrors) {
      const firstFieldError = Object.values(body.fieldErrors)[0];
      if (firstFieldError) {
        return firstFieldError;
      }
    }

    if (body?.message) {
      return body.message;
    }

    if (!error.response) {
      return tr("You appear to be offline. Please try again.");
    }
  }

  if (error instanceof Error && error.message) {
    return error.message;
  }

  return fallback;
}
