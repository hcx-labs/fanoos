import { useEffect, useState } from "react";
import { Check, Copy, ExternalLink, LogOut, ShieldAlert } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Spinner } from "@/components/ui/spinner";
import { api } from "@/lib/api";
import type { SignedInSetup as State } from "@/lib/types";

/**
 * Server-wide signed-in playback (owner only): the streaming service signs in to a secondary
 * Google account, and every YouTube video plays through it. Until then, YouTube doesn't play.
 */
export function SignedInPlayback() {
  const [state, setState] = useState<State | null>(null);
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState(false);

  // Poll while something is in progress.
  useEffect(() => {
    let live = true;
    const load = () => api<State>("/admin/b/youtube/signed-in").then((s) => live && setState(s), () => {});
    void load();
    const timer = window.setInterval(() => {
      if (state?.status === "starting" || state?.status === "waiting" || state?.status === "external") void load();
    }, 2500);
    return () => {
      live = false;
      window.clearInterval(timer);
    };
  }, [state?.status]);

  const run = async (path: string, done?: string) => {
    setBusy(true);
    try {
      setState(await api<State>(path, { body: {} }));
      if (done) toast(done);
    } catch (e) {
      toast.error("Something went wrong", { description: (e as Error).message });
    } finally {
      setBusy(false);
    }
  };

  if (!state) return <div className="p-4"><Spinner className="text-muted-foreground" /></div>;

  return (
    <div className="space-y-4 p-4">
      {state.status === "off" && (
        <>
          <p className="text-sm">
            YouTube videos play through a Google account signed in here. <span className="font-medium">Until one is, YouTube doesn't play.</span>
          </p>
          <p className="text-muted-foreground flex gap-2 text-xs">
            <ShieldAlert className="text-brand-strong mt-0.5 size-3.5 shrink-0" />
            Use a secondary account. Google sees that account play every video watched on this server, and unofficial clients carry some risk of
            restrictions. For age-restricted videos it needs to be 18+ and age-verified.
          </p>
          <Button onClick={() => void run("/admin/b/youtube/signed-in/start")} disabled={busy}>
            {busy && <Spinner />} Sign in with Google
          </Button>
        </>
      )}

      {state.status === "starting" && (
        <p className="text-muted-foreground flex items-center gap-2 text-sm">
          <Spinner /> Starting the streaming service…
        </p>
      )}

      {state.status === "waiting" && (
        <div className="space-y-4">
          <ol className="text-muted-foreground list-decimal space-y-1 pl-5 text-sm">
            <li>
              Open{" "}
              <a href={state.url} target="_blank" rel="noreferrer noopener" className="text-foreground font-medium underline-offset-4 hover:underline">
                {state.url.replace(/^https?:\/\/(www\.)?/, "")}
              </a>{" "}
              on any device.
            </li>
            <li>Enter this code and choose the account to use.</li>
          </ol>
          <div className="flex flex-wrap items-center gap-3">
            <code className="bg-muted rounded-xl px-4 py-2.5 font-mono text-2xl font-semibold tracking-[0.2em]">{state.code}</code>
            <Button
              variant="outline"
              onClick={() => {
                void navigator.clipboard?.writeText(state.code);
                setCopied(true);
                setTimeout(() => setCopied(false), 1500);
              }}
            >
              {copied ? <Check /> : <Copy />} {copied ? "Copied" : "Copy code"}
            </Button>
            <Button variant="outline" asChild>
              <a href={state.url} target="_blank" rel="noreferrer noopener">
                <ExternalLink /> Open Google
              </a>
            </Button>
          </div>
          <p className="text-muted-foreground flex items-center gap-2 text-xs">
            <Spinner className="size-3" /> Waiting for you to approve… this page updates by itself.
          </p>
          {!state.external && (
            <Button variant="ghost" size="sm" onClick={() => void run("/admin/b/youtube/signed-in/sign-out", "Sign-in cancelled")} disabled={busy}>
              Cancel
            </Button>
          )}
        </div>
      )}

      {state.status === "external" && (
        <div className="space-y-3 text-sm">
          <p>
            In Docker, the streaming service runs as its own container, <code className="bg-muted rounded px-1 py-0.5 text-xs">companion</code>, and isn't
            answering. Start it next to <code className="bg-muted rounded px-1 py-0.5 text-xs">compose.yaml</code>:
          </p>
          <pre className="bg-muted overflow-x-auto rounded-lg p-3 text-xs">docker compose up -d companion</pre>
          <p className="text-muted-foreground flex items-center gap-2 text-xs">
            <Spinner className="size-3 shrink-0" /> Waiting for it to start… the code to sign in with appears here. Use a secondary Google account; the
            sign-in is kept in the container's volume, across restarts.
          </p>
        </div>
      )}

      {state.status === "ready" && state.external && (
        <p className="flex items-start gap-2 text-sm">
          <Check className="text-like mt-0.5 size-4 shrink-0" />
          <span>
            Signed in. YouTube videos play through this account. To sign out, delete the saved sign-in from its volume,{" "}
            <code className="bg-muted rounded px-1 py-0.5 text-xs">docker run --rm -v fanoos_companion-signed-in-session:/s alpine rm /s/oauth-credentials.json</code>, then
            restart it: <code className="bg-muted rounded px-1 py-0.5 text-xs">docker compose restart companion</code>. A new code then appears here; YouTube
            doesn't play until you sign in again.
          </span>
        </p>
      )}

      {state.status === "ready" && !state.external && (
        <div className="flex flex-wrap items-center gap-3">
          <p className="flex flex-1 items-center gap-2 text-sm">
            <Check className="text-like size-4" /> Signed in. YouTube videos play through this account.
          </p>
          <Button variant="outline" onClick={() => void run("/admin/b/youtube/signed-in/sign-out", "Signed out. YouTube won't play until you sign in again")} disabled={busy}>
            <LogOut /> Sign out
          </Button>
        </div>
      )}

      {state.status === "error" && (
        <div className="space-y-3">
          <p className="text-destructive text-sm">{state.error}</p>
          <Button onClick={() => void run("/admin/b/youtube/signed-in/start")} disabled={busy}>
            {busy && <Spinner />} Try again
          </Button>
        </div>
      )}
    </div>
  );
}
