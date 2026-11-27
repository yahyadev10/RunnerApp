import { LoginForm } from "@/features/authentication/LoginForm";
import { AuthShell } from "@/features/authentication/AuthShell";

export default function LoginScreen() {
  return (
    <AuthShell
      title="Run smarter."
      subtitle="Your adaptive coach learns from every session and adjusts the plan to your real progress."
    >
      <LoginForm />
    </AuthShell>
  );
}
