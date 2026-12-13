import { serviceConfig } from "../../kit/src/env.ts";

const env = process.env;
const base = serviceConfig("youtube", 8788);

export const config = {
  ...base,
  google: {
    clientId: env.GOOGLE_CLIENT_ID ?? "",
    clientSecret: env.GOOGLE_CLIENT_SECRET ?? "",
    get configured() {
      return Boolean(this.clientId && this.clientSecret);
    },
    /** Google returns here (through core's proxy). Register it in the Google OAuth client. */
    redirectUri: env.GOOGLE_REDIRECT_URI || new URL("/api/b/youtube/public/oauth/callback", base.publicUrl).toString(),
  },
  /** YouTube Data API key for public lookups (video stats, categories); saves linked accounts' quota. */
  youtubeApiKey: env.YOUTUBE_API_KEY ?? "",
  /** Invidious companion, signed in to a Google account: streams every video. */
  companion: {
    url: (env.COMPANION_URL || "http://127.0.0.1:8282").replace(/\/$/, ""),
    /** Its volume, read-only (Docker): where it leaves the google.com/device code to enter. */
    dir: env.COMPANION_DIR ?? "",
    secret: env.COMPANION_SECRET ?? "",
  },
};
