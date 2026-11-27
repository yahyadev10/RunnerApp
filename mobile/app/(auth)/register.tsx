import { AuthShell } from "@/features/authentication/AuthShell";
import { RegisterForm } from "@/features/authentication/RegisterForm";

export default function RegisterScreen() {
  return (
    <AuthShell
      title="Start your journey."
      subtitle="Create your account. In the next phase you will set your objective, experience and weekly availability."
    >
      <RegisterForm />
    </AuthShell>
  );
}
