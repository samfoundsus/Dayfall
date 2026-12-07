# Preserve annotations and stack-trace metadata for crash diagnostics.
-keepattributes *Annotation*,SourceFile,LineNumberTable

# Keep Android entry points referenced in AndroidManifest.xml and res/xml/wallpaper.xml.
-keep class com.samfoundsus.dayfall.MainActivity { *; }
-keep class com.samfoundsus.dayfall.service.DayfallWallpaperService { *; }
-keep class com.samfoundsus.dayfall.service.DayfallWallpaperService$** { *; }

# Keep WallpaperService, Engine, and BroadcastReceiver subclasses intact across processes.
-keep public class * extends android.service.wallpaper.WallpaperService {
    public *;
    protected *;
}
-keep class * extends android.service.wallpaper.WallpaperService$Engine {
    public *;
    protected *;
}
-keep class * extends android.content.BroadcastReceiver {
    public void onReceive(android.content.Context, android.content.Intent);
}

# Keep ViewModel constructors instantiated reflectively by AndroidX ViewModelProvider.
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# Keep BuildConfig fields read at runtime (VERSION_NAME, GITHUB_REPO, BUILD_DATE).
-keep class com.example.BuildConfig { *; }

# Keep Library JSON model classes and persisted data enums intact.
-keep class com.samfoundsus.dayfall.data.SavedPair { *; }
-keep class com.samfoundsus.dayfall.data.SavedPairJson { *; }
-keep class com.samfoundsus.dayfall.data.SlotDraft { *; }
-keep class com.samfoundsus.dayfall.data.DraftState { *; }
-keep class com.samfoundsus.dayfall.imagegen.NormalizedCropRect { *; }
-keepclassmembers enum com.samfoundsus.dayfall.data.* {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Compose runtime internals and generated composable methods safe under R8.
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}
-dontwarn androidx.compose.**
