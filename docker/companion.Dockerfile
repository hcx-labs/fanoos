# The streaming companion: upstream companion from vendor/invidious-companion plus
# companion-videoplayback.patch. When YouTube's WEB client returns no stream URLs, upstream falls
# back to TV_SIMPLY / ANDROID_VR, which now need a GVS PO token: googlevideo answers 403 past the
# first ~1 MB of audio, so playback stops after a few seconds. The patch falls back to the TV
# client first, as a Samsung Tizen TV (yt-dlp's tv_samsung; LuanRT/YouTube.js#1325), which
# streams in full without a PO token. It also probes googlevideo with a one-byte GET instead of a
# HEAD (a refused HEAD makes googlevideo refuse the URL from then on). See
# iv-org/invidious-companion#413. Go back to the upstream image
# (quay.io/invidious/invidious-companion) once upstream fixes it.
FROM denoland/deno:bin-2.9.8 AS deno-bin

FROM debian:13-slim AS builder
RUN apt-get update && apt-get install -y --no-install-recommends patch && rm -rf /var/lib/apt/lists/*
COPY --from=deno-bin /deno /usr/bin/deno
WORKDIR /app
COPY vendor/invidious-companion/deno.jsonc vendor/invidious-companion/deno.lock ./
COPY vendor/invidious-companion/src ./src
COPY vendor/invidious-companion/config ./config
COPY docker/companion-videoplayback.patch /tmp/
RUN patch -p1 < /tmp/companion-videoplayback.patch
RUN mkdir -p /var/tmp/youtubei.js && deno compile \
    --include ./src/lib/helpers/youtubePlayerReq.ts --include ./src/lib/helpers/getFetchClient.ts \
    --output invidious_companion \
    --allow-import=github.com:443,jsr.io:443,cdn.jsdelivr.net:443,esm.sh:443,deno.land:443 \
    --allow-net --allow-env --allow-read --allow-sys=hostname \
    --allow-write=/var/tmp/youtubei.js,/tmp/invidious-companion.sock,/tmp/companionsock \
    src/main.ts

FROM gcr.io/distroless/cc:nonroot
WORKDIR /app
COPY --from=builder /app/invidious_companion ./
COPY --from=builder /app/config ./config
COPY --from=builder --chown=nonroot:nonroot /var/tmp/youtubei.js /var/tmp/youtubei.js
ENV SERVER_BASE_PATH=/companion HOST=0.0.0.0 PORT=8282
EXPOSE 8282
ENTRYPOINT ["/app/invidious_companion"]
