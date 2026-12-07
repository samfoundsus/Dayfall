# Dayfall

**Dayfall** (`com.samfoundsus.dayfall`) is a minimal, battery-friendly native Android live wallpaper that automatically switches between a light-mode wallpaper and a dark-mode wallpaper when your phone's system theme changes.

Built with Kotlin and Jetpack Compose (Material 3 + Material You dynamic color), Dayfall draws only once per theme, visibility, or surface change—no background animation loop, minimal RAM usage (only the active mode's downsampled bitmap stays in memory), and native `WallpaperColors` reporting on Android 8.1+.

---

## Roadmap (Phases 1–7)

- **Phase 1 — Core engine (Current):** `DayfallWallpaperService` with center-crop rendering, `UI_MODE_NIGHT_MASK` detection, single-bitmap memory management with `inSampleSize` downsampling, `onComputeColors()`, bundled light/dark test wallpapers behind `WallpaperRepository`, Material 3 setup screen, and GitHub Actions APK builds.
- **Phase 2 — Custom image picker:** Select personal light and dark images via the Android Photo Picker, persisted in app-private storage through `WallpaperRepository`.
- **Phase 3 — Automatic counterpart generation:** Generate a matching dark or light counterpart automatically from a single chosen image.
- **Phase 4 — Blur & dim controls:** Optional per-mode blur and dimming transforms applied before drawing.
- **Phase 5 — Manual accent override:** Custom Material You seed / accent color overrides hooked into `DayfallEngine.onComputeColors()`.
- **Phase 6 — Saved pairs library:** Save, organize, and quickly switch between multiple light/dark wallpaper pairs.
- **Phase 7 — Wallppr import:** Import existing paired wallpaper packs from Wallppr.

---

## Project Structure

```text
app/src/main/java/com/samfoundsus/dayfall/
├── MainActivity.kt                  # Single-activity entry point & live wallpaper intent launcher
├── data/
│   └── WallpaperRepository.kt       # Image loading & BitmapFactory.Options inSampleSize downsampling
├── service/
│   └── DayfallWallpaperService.kt   # WallpaperService, center-crop canvas rendering & WallpaperColors
└── ui/
    ├── DayfallScreen.kt             # Material 3 Pixel-style home screen & side-by-side preview
    ├── DayfallViewModel.kt          # Active wallpaper status & system theme state
    └── theme/                       # Dynamic color theme, shapes, and typography
```

---

## Building Locally

### Prerequisites
- JDK 17+
- Android SDK (compileSdk 36 / minSdk 26)

### Build a Debug APK

1. Ensure a local `debug.keystore` exists in the repository root (if not present, decode `debug.keystore.base64` or generate one):

   ```bash
   keytool -genkeypair -v -keystore debug.keystore \
     -storepass android -alias androiddebugkey -keypass android \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```

2. Run the Gradle wrapper:

   ```bash
   ./gradlew assembleDebug
   ```

   On Windows:

   ```cmd
   gradlew.bat assembleDebug
   ```

3. The debug APK is written to:

   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```

4. Run unit tests:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

---

## Downloading APKs from GitHub Actions

Every push to any branch (and any manual trigger via **Run workflow**) runs `.github/workflows/build-apk.yml`:

1. Open your repository on GitHub and click the **Actions** tab.
2. Select the latest **Build Debug APK** workflow run.
3. Under **Artifacts**, download **Dayfall-debug-apk** (retained for 30 days).
4. Unzip the archive and sideload the `.apk` onto your Android device (Android 8.0 / API 26 or newer).

---

## Setting Up Signed Release Builds

Tagging a commit with `v*` (for example `v0.1.0`) triggers `.github/workflows/release-apk.yml`, which builds a signed release APK and attaches it to a GitHub Release.

### 1. Create a Release Keystore (if you don't already have one)

```bash
keytool -genkeypair -v -keystore dayfall-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```

### 2. Base64-Encode the Keystore

**macOS / Linux:**
```bash
base64 -w 0 dayfall-release.jks   # Linux
base64 -i dayfall-release.jks     # macOS
```

**Windows (PowerShell):**
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("dayfall-release.jks"))
```

### 3. Add GitHub Repository Secrets

Go to **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded contents of your `.jks` keystore file |
| `KEYSTORE_PASSWORD` | Password for the keystore |
| `KEY_ALIAS` | Key alias inside the keystore (e.g. `upload`) |
| `KEY_PASSWORD` | Password for the signing key |

### 4. Publish a Release

```bash
git tag v0.1.0
git push origin v0.1.0
```

GitHub Actions will sign `app-release.apk` and publish it automatically under **Releases**.
