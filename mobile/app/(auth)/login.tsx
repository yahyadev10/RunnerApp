import { tr } from "@/i18n";
import { LoginForm } from "@/features/authentication/LoginForm";
import { AuthShell } from "@/features/authentication/AuthShell";

export default function LoginScreen() {
  return (
    <AuthShell
      title={tr("Run smarter.")}
      subtitle={tr("Your adaptive coach learns from every session and adjusts the plan to your real progress.")}
    >
      <LoginForm />
    </AuthShell>
  );
}
