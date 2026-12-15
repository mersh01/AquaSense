import { auth, signIn, signOut } from "@/auth";

export async function AuthNav() {
  const session = await auth();
  if (!session?.user) {
    return (
      <form
        action={async () => {
          "use server";
          await signIn("keycloak");
        }}
      >
        <button
          type="submit"
          className="text-sm text-sky-700 hover:text-sky-900"
        >
          Sign in
        </button>
      </form>
    );
  }

  return (
    <SignOutForm label={session.user.email ?? session.user.name ?? "Account"} />
  );
}

function SignOutForm({ label }: { label: string }) {
  return (
    <form
      action={async () => {
        "use server";
        await signOut();
      }}
      className="flex items-center gap-2"
    >
      <span className="text-xs text-slate-500">{label}</span>
      <button type="submit" className="text-sm text-slate-600 hover:text-sky-800">
        Sign out
      </button>
    </form>
  );
}