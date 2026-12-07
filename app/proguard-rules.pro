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

# Keep BuildConfig fields read at runtime (VERSION_NAME, GITHUB_REPO).
-keep class com.example.BuildConfig { *; }

# Keep persisted data enums intact for SharedPreferences name/valueOf lookups.
-keepclassmembers enum com.samfoundsus.dayfall.data.* {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Compose runtime internals and generated composable methods safe under R8.
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}
-dontwarn androidx.compose.**
