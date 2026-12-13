#!/usr/bin/env bash
# Runs Invidious companion (vendor/invidious-companion), the streaming service, signed in to a
# Google account. The YouTube backend starts it itself once you sign in from Settings → Signed-in
# playback, and again on boot when a sign-in is saved; run it by hand only to watch its log.
#
# It listens on 127.0.0.1 only; the YouTube backend (services/youtube) talks to it and proxies
# media to browsers. Settings come from services/youtube/.env (COMPANION_*).
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"

if [ ! -f vendor/invidious-companion/deno.jsonc ]; then
  git submodule update --init vendor/invidious-companion
fi

set -a
# shellcheck disable=SC1091
[ -f services/youtube/.env ] && . services/youtube/.env
set +a

: "${COMPANION_SECRET:?Set COMPANION_SECRET (exactly 16 characters) in services/youtube/.env}"
export SERVER_SECRET_KEY="$COMPANION_SECRET"
export HOST="127.0.0.1"

# The Google session is kept here across restarts (the folder name predates the anonymous
# instance's removal; keeping it keeps existing sign-ins).
cache="${COMPANION_CACHE_ROOT:-$root/services/youtube/data}/companion-signed-in"
mkdir -p "$cache"
export CACHE_DIRECTORY="$cache"

export PORT="${COMPANION_PORT:-8282}"
if [ -n "${COMPANION_COOKIES:-}" ]; then
  export YOUTUBE_SESSION_COOKIES="$COMPANION_COOKIES"
else
  # Device sign-in: the log prints a google.com/device code on first start;
  # credentials are then cached in $cache.
  export YOUTUBE_SESSION_OAUTH_ENABLED=true
fi

cd vendor/invidious-companion
exec deno run \
  --allow-import=github.com:443,jsr.io:443,cdn.jsdelivr.net:443,esm.sh:443,deno.land:443 \
  --allow-net --allow-env --allow-sys=hostname \
  --allow-read=.,"$cache" \
  --allow-write="$cache" \
  src/main.ts
