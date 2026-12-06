# Fanoos for Android

A native Android client for a Fanoos server: Kotlin, Jetpack Compose with Material 3 Expressive, and Media3 (ExoPlayer) for playback. It talks to the same `/api` as the web app, so accounts, linked services, Watch later, history, resume positions and settings are shared with the browser and the desktop app.

It does not bundle a server. Run Fanoos somewhere (see the root [README](../../README.md)) and point the app at it.

## What's in it

- **Home**: hero carousel, Continue watching, New episodes, and the feed grouped into Today / This week / This month / Earlier, with pull to refresh.
- **Following**: channels, shows and libraries across services, filterable.
- **Search**: per-service results; paste a YouTube or Crunchyroll link to open it directly. Share a link to Fanoos from any app to open it too.
- **Library**: Watch later and History (swipe to remove).
- **Channels and shows**: banner, follow, seasons, infinite scroll.
- **Player**: DASH/HLS/progressive streams, Widevine for services that need it, subtitles (WebVTT, ASS, server-rendered), audio languages and dubs, quality and speed, chapters, SponsorBlock and intro/credits segments (skip, mute or a Skip button, per your settings), double-tap to seek, full screen, picture-in-picture, system media controls, autoplay next, and ambient mode (a glow from the video's colours behind it).
- **Mini player**: going back from a video keeps it playing in a small player above the tabs; tap to expand, swipe down to stop.
- **Watch page**: SponsorBlock summary with what gets skipped, DeArrow title indicator, comments (prefetched), Up next.
- **Reporting** as the web player does: resume positions, positions to services that track them, watch-time beats for Analytics, and playback-session keep-alive.
- **Settings**: theme (system, light, dark), optional wallpaper colours (Material You), and the account settings shared with the web app.

Sign-in uses email and password, or "Continue with <provider>" on servers with single sign-on (OIDC): the provider's page opens in the app and the session carries over. Passkeys work in the browser only. Linking YouTube, Crunchyroll and Plex accounts is done in Fanoos on the web.

## Building

Requirements: JDK 17 or newer, Android SDK with platform `android-37.2` (`sdkmanager "platforms;android-37.2"`).

```sh
cd apps/android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # if ANDROID_HOME isn't set
./gradlew :app:assembleDebug                           # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug                            # onto a connected device or emulator
```

The release build (`./gradlew :app:assembleRelease`) is minified. It's signed with the release key when `FANOOS_KEYSTORE`, `FANOOS_KEYSTORE_PASSWORD`, `FANOOS_KEY_ALIAS` and `FANOOS_KEY_PASSWORD` are set, and with the debug key otherwise, so local builds stay installable. The version comes from the root `package.json` (0.4.4 is version code 404).

## Releases

The Release workflow (`.github/workflows/release.yml`) builds a signed APK from the release tag and attaches it to the GitHub release as `fanoos-<version>.apk`. It reads the key from the repository secrets `ANDROID_KEYSTORE_BASE64` (the keystore, base64-encoded), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. Keep a backup of the keystore: Android only installs an update over an app signed with the same key.

## Connecting

Enter the address you use in the browser, such as `fanoos.example.com` (HTTPS is assumed) or `192.168.1.20:8787` (HTTP is assumed for local addresses). Fanoos core only accepts state-changing requests from its `PUBLIC_URL` origin; the app sends that origin, and learns it from the server's reply if the address you typed differs (behind a proxy, for example).

### Developing against a local server

An emulator reaches the host at `10.0.2.2`, but the cleanest setup is a port forward, so the app and the server agree on the origin:

```sh
PUBLIC_URL=http://localhost:8787 npm run dev   # repository root; the web app's dev origin won't pass the check meanwhile
adb reverse tcp:8787 tcp:8787                  # then connect the app to localhost:8787
```

Emulator video decoders are unreliable. When a decoder fails mid-stream the player skips it and retries on the next one (usually the software decoder), then once more preferring H.264.

## Layout

- `data/`: HTTP client (session cookie, origin header), API, models, the synced app-data document, session state.
- `ui/theme/`: colours (projector amber on warm neutrals), Bricolage Grotesque and Inter, shapes, expressive motion.
- `ui/components/`: cards, thumbnails, shelves, skeletons, the lantern logo.
- `ui/screens/`: sign-in, Home, Following, Search, Library, Channel, Watch, Settings.
- `ui/player/`: the player model (ExoPlayer, reporting, segments) and its controls.
- `ui/nav/`: routes, navigation and the shared-element transitions from thumbnails to the player.
