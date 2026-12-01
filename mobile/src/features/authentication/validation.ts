import { tr } from "@/i18n";
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateFullName(value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return tr("Full name is required.");
  }
  if (trimmed.length < 2) {
    return tr("Full name must be at least 2 characters.");
  }
  if (trimmed.length > 120) {
    return tr("Full name must be at most 120 characters.");
  }
  return null;
}

export function validateEmail(value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return tr("Email is required.");
  }
  if (!EMAIL_PATTERN.test(trimmed)) {
    return tr("Enter a valid email address.");
  }
  return null;
}

export function validateNewPassword(value: string): string | null {
  if (!value) {
    return tr("Password is required.");
  }
  if (value.length < 8) {
    return tr("Password must be at least 8 characters.");
  }
  if (value.length > 72) {
    return tr("Password must be at most 72 characters.");
  }
  return null;
}

export function validatePasswordConfirmation(password: string, confirmation: string): string | null {
  if (!confirmation) {
    return tr("Please confirm your password.");
  }
  if (password !== confirmation) {
    return tr("Passwords do not match.");
  }
  return null;
}
