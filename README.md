# Dayfall

**Dayfall** (`com.samfoundsus.dayfall`) is a minimal, battery-friendly native Android live wallpaper that automatically switches between a light-mode wallpaper and a dark-mode wallpaper when your phone's system theme changes.

Built with Kotlin and Jetpack Compose (**Material 3 Expressive** + Material You dynamic color + Google Sans Flex), Dayfall runs its live wallpaper engine in a dedicated `:wallpaper` process, draws only when the theme, image, or home-screen parallax offset changes, releases bitmaps whenever hidden or backgrounded, and updates system `WallpaperColors` on every switch.

---

## Features

- **Material 3 Expressive UI:** Spring-driven motion (`MotionScheme.expressive()`), variable `Google Sans Flex` typography across all baseline and emphasized styles, morphing buttons/chips/toggles, floating editor toolbar, segmented settings groups, expressive loading and wavy progress indicators, and full respect for system "Remove animations".
- **Contrast controls:** **Settings → Appearance → Contrast** offers **Standard**, **Medium**, and **High** levels that strengthen text, outlines, and container separation in both light and dark modes (including Android 13 dynamic color).
- **Two-image mode:** Pick separate light and dark photos with the zero-permission Android Photo Picker and crop each to your screen's 9:19.5 frame.
- **One-image auto mode:** Pick a single photo and let Dayfall generate the opposite light or dark counterpart on device using per-pixel Oklab lightness and chroma remapping (`Soft` and `Flip` styles, live `Strength` slider).
- **Draft & Apply workflow:** Every edit happens safely in a persisted draft and goes live only when you tap **Apply** (or **Set wallpaper**), with **Discard** and **Undo** support.
- **Per-slot editor:** Adjust **Blur** (0–100), **Dim** (0–40% black overlay applied after blur), **Accent** (28 curated swatches + custom hue/saturation picker for Material You system theming), **Position**, and **Replace** with instant live previews.
- **Saved Pairs Library:** Save up to 30 light/dark wallpaper pairs locally (source crops + thumbnails + metadata), load into draft with Undo, apply immediately, rename, duplicate, or delete with a 5-second Undo bar.
- **Share from Gallery:** Share 1 or 2 images directly from any gallery app into Dayfall. Single images open in One-image crop; two images automatically assign Light and Dark by filename (`light` / `dark`) or mean Oklab lightness with a one-tap **Swap** button.
- **Parallax:** Optional home-screen horizontal parallax shift (renders 12% wider and translates via `Matrix` in `onOffsetsChanged` with no animation loops, skipping lock-screen previews and single-page launchers).
- **Home & lock screen control:** Reopen the system live wallpaper picker anytime via **Change screens** or **Settings → Home and lock screen**.
- **Themed adaptive icon:** Minimal flat geometric vector adaptive icon with Android 13+ monochrome themed icon support and Android 12+ system splash screen.

---

## Building Locally

### Prerequisites
- JDK 17+
- Android SDK (`compileSdk 37`, `targetSdk 36`, `minSdk 26`)

### Build a Debug APK

1. Ensure a local `debug.keystore` exists in the repository root (decode `debug.keystore.base64` or generate one):

   ```bash
   keytool -genkeypair -v -keystore debug.keystore \
     -storepass android -alias androiddebugkey -keypass android \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```

2. Build the debug APK:

   ```bash
   ./gradlew assembleDebug
   ```

3. Run unit tests:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

4. Run release lint and R8 verification:

   ```bash
   ./gradlew lintVitalRelease :app:minifyReleaseWithR8
   ```

---

## Setting Up Release Signing (Directly on GitHub)

GitHub Actions generates your release keystore once in the cloud—no local keystore tools required:

1. Open your repository on GitHub and click **Actions → Create Release Keystore → Run workflow**.
2. Once the workflow finishes, download the `dayfall-release-keystore` artifact (expires after 1 day) and back up the `.p12` file somewhere safe **outside GitHub** (such as a password manager or encrypted cloud drive).
3. Copy the four values from the workflow **Summary** into **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS` (`dayfall`)
   - `KEY_PASSWORD`
4. Delete the completed **Create Release Keystore** workflow run so its summary no longer displays your keystore values.

> **Keystore Backup Warning:** Never lose your `.p12` release keystore file or its passwords. Android requires every update to be signed with the exact same certificate. If you lose the keystore and create a new one, every user (including you) must **uninstall Dayfall—losing all saved drafts and library pairs—before installing future updates**. The workflow refuses to run again once `KEYSTORE_BASE64` is set.

---

## Publishing a Release

Every push to `main` (ignoring Markdown-only changes) automatically runs the **Publish Release** workflow (`.github/workflows/publish.yml`), which can also be triggered manually via **Actions → Publish Release → Run workflow**:

1. Verifies all four release signing secrets are present (fails immediately rather than publishing a debug-signed APK).
2. Computes `versionCode = 1000 + github.run_number` and `versionName = 1.0.<run_number>`.
3. Builds the signed, R8-minified APK (`Dayfall-<versionName>.apk`).
4. Publishes a GitHub Release tagged `v<versionName>`, attaches the APK, generates release notes, marks it as **Latest**, and logs the SHA-256 checksum in the workflow summary.

---

## How the Update Checker Works

Dayfall checks `https://api.github.com/repos/samfoundsus/Dayfall/releases/latest` (configured via `GITHUB_REPO` in `app/build.gradle.kts`) using Android's built-in `HttpURLConnection`:

- **Automatic checks:** Enabled by default in **Settings → Updates → Check automatically** and rate-limited to at most once every 24 hours on app launch—no background jobs, wake locks, or polling.
- **Manual checks:** Tap **Settings → Updates → Check for updates** at any time.
- **Public repository required:** Because the checker makes unauthenticated read-only requests to the GitHub Releases API, the repository must be public for update checks and browser APK downloads to work.
