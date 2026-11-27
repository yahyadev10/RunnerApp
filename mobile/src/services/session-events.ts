type SessionExpiredListener = () => void;

let listener: SessionExpiredListener | null = null;

export function setSessionExpiredListener(next: SessionExpiredListener | null): void {
  listener = next;
}

export function notifySessionExpired(): void {
  listener?.();
}
