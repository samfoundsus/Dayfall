# Dayfall

**Dayfall** (`com.samfoundsus.dayfall`) is a minimal, battery-friendly native Android live wallpaper that automatically switches between a light-mode wallpaper and a dark-mode wallpaper when your phone's system theme changes.

Built with Kotlin and Jetpack Compose (Material 3 + Material You dynamic color), Dayfall runs its live wallpaper engine in a dedicated `:wallpaper` process, draws only once per theme or image change, releases its bitmap whenever hidden, updates `WallpaperColors` on every switch, and includes an on-device Oklab auto-generator for creating a matching light or dark counterpart from a single photo.

---

## Roadmap (Phases 1–7)

- **Phase 1 — Core engine (Done):** `DayfallWallpaperService` with center-crop rendering, `UI_MODE_NIGHT_MASK` detection, single-bitmap memory management, `onComputeColors()`, and bundled placeholders.
- **Phase 2 — Pixel UI & manual two-image mode (Done):** Native Pixel Material 3 redesign, zero-permission Photo Picker, interactive 9:19.5 crop screen, separate `:wallpaper` process, explicit broadcast reload, and `<= 512 px` UI thumbnails.
- **Phase 3 — One-image auto mode, signing, shrinking & in-app updates (Current):** One-image auto mode using per-pixel Oklab lightness/chroma remapping (`Soft` and `Flip` styles, live `Strength` slider), R8 minification & resource shrinking, GitHub-hosted keystore generation, signed CI/release APKs, and in-app update checks in Settings.
- **Phase 4 — Blur & dim controls:** Optional per-mode blur and dimming transforms.
- **Phase 5 — Manual accent override:** Custom Material You seed / accent color overrides hooked into `DayfallEngine.onComputeColors()`.
- **Phase 6 — Saved pairs library:** Save, organize, and quickly switch between multiple light/dark wallpaper pairs.
- **Phase 7 — Wallppr import:** Import existing paired wallpaper packs from Wallppr.

---

## Project Structure

```text
app/src/main/java/com/samfoundsus/dayfall/
├── MainActivity.kt                  # Edge-to-edge activity, Photo Picker & screen routing
├── data/
│   ├── DayfallPreferences.kt        # Persisted mode, auto settings & update check timestamp
│   └── WallpaperRepository.kt       # ImageDecoder/BitmapFactory decoding, crop save & thumbnails
├── imagegen/
│   └── OklabRemapper.kt             # Pure per-pixel Oklab lightness/chroma remapping
├── service/
│   └── DayfallWallpaperService.kt   # Dedicated :wallpaper process engine & WallpaperColors
├── update/
│   └── UpdateChecker.kt             # GitHub Releases API check using HttpURLConnection
└── ui/
    ├── HomeScreen.kt                # Pixel-style home screen with Two/One image modes
    ├── CropScreen.kt                # Interactive 9:19.5 pinch-and-drag cropper
    ├── SettingsScreen.kt            # About version & Check for updates screen
    ├── HomeViewModel.kt             # UI state, live 360px preview remap & update checks
    └── theme/                       # Dynamic color Material 3 theme & Roboto Flex typography
```

---

## Building Locally

### Prerequisites
- JDK 17+
- Android SDK (`compileSdk 36`, `minSdk 26`)

### Build a Debug APK

1. Ensure a local `debug.keystore` exists in the repository root (if not present, decode `debug.keystore.base64` or generate one):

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

---

## Downloading APKs from GitHub Actions

Every push to any branch runs `.github/workflows/build-apk.yml`:

1. Open your repository on GitHub and click the **Actions** tab.
2. Open the latest **Build APK** workflow run.
3. Under **Artifacts**, download `Dayfall-<versionName>.apk` (retained for 30 days) and install it on your device.

Once the release signing secrets below are configured, every dev build and every tagged release uses the **same signing key**, so newer APKs always install directly over older ones without uninstalling.

---

## Setting Up Release Signing (Directly on GitHub)

You do **not** need Termux, Linux, or any local keystore tools. GitHub Actions generates your release keystore once in the cloud:

1. In your GitHub repository, click the **Actions** tab.
2. In the left sidebar, click **Create Release Keystore**.
3. Click **Run workflow** (on the right) and confirm **Run workflow**.
4. Wait for the run to turn green, then click into the completed workflow run.
5. Under **Artifacts**, download `dayfall-release-keystore` (it expires automatically after 1 day) and save the `.p12` file somewhere safe **outside GitHub** (for example, your password manager or encrypted cloud drive).
6. Scroll up to the workflow's **Summary** section and keep it open in a tab.
7. Open **Settings → Secrets and variables → Actions** in a second tab and click **New repository secret** four times to add:
   - `KEYSTORE_BASE64` — the full Base64 block from the job summary
   - `KEYSTORE_PASSWORD` — the store password from the job summary
   - `KEY_ALIAS` — `dayfall`
   - `KEY_PASSWORD` — the key password from the job summary
8. Return to the **Actions** tab, open the **Create Release Keystore** run, click the **⋯** menu in the top-right corner, and click **Delete workflow run** so the summary no longer exposes your keystore values.

> **Warning:** Never lose your `.p12` keystore file or its passwords. Android verifies that every update is signed with the exact same certificate—if you lose the keystore and generate a new one, every user (including you) will have to **uninstall Dayfall and lose their saved wallpapers** before installing future updates. The workflow automatically refuses to run again once `KEYSTORE_BASE64` is configured.

---

## Publishing a Release & In-App Updates

See [`RELEASING.md`](RELEASING.md) for the quick release command (`git tag v0.2.0 && git push origin v0.2.0`).

> **Public Repository Requirement:** Dayfall's in-app update checker queries `https://api.github.com/repos/<OWNER>/<REPO>/releases/latest` without authentication (configured via `GITHUB_REPO` in `app/build.gradle.kts`, default `samfoundsus/Dayfall`). **Your GitHub repository must be public** for in-app update checks and browser APK downloads to work.
