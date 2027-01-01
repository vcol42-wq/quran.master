# ProGuard & R8 Optimization Rules for Release Build

-repackageclasses
-allowaccessmodification

# Keep Adhan library calculation models
-keep class com.batoulapps.adhan.** { *; }

# Keep Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep class com.sabah.bikhushue.QuranDatabase { *; }
-keep class com.sabah.bikhushue.AyahEntity { *; }
-keep class com.sabah.bikhushue.AzkarItem { *; }
-keep class com.sabah.bikhushue.ChatMessage { *; }
-keep class com.sabah.bikhushue.IndexItem { *; }
-keep class com.sabah.bikhushue.VerseBlock { *; }
-keep class com.sabah.bikhushue.FortiesHadithItem { *; }
-keep class com.sabah.bikhushue.HadithBook { *; }
-keep class com.sabah.bikhushue.data.model.** { *; }
-keep class com.sabah.bikhushue.ui.athan.AthanUiState { *; }
-keep class com.sabah.bikhushue.data.repository.TodayPrayersSchedule { *; }
-keep class com.sabah.bikhushue.data.repository.PrayerDisplayItem { *; }
-keep class com.sabah.bikhushue.data.repository.NextPrayerInfo { *; }
-keep class com.sabah.bikhushue.data.repository.PrayerSettings { *; }

# Keep Custom Views used in XML layouts
-keep public class com.sabah.bikhushue.BeadsCircleView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keep public class com.sabah.bikhushue.SpiralBeadsView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keep public class com.sabah.bikhushue.NebulaView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keep public class com.sabah.bikhushue.BeadedFrameLayout {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Keep Offline Quran Audio, Car/Watch modes, Android Auto MediaBrowserService & Backup models
-keep class com.sabah.bikhushue.QuranCarMediaService { *; }
-keep class com.sabah.bikhushue.CarModeActivity { *; }
-keep class com.sabah.bikhushue.WatchModeActivity { *; }
-keep class com.sabah.bikhushue.utils.QuranReciter { *; }
-keep class com.sabah.bikhushue.utils.ReciterOfflineStats { *; }
-keep class com.sabah.bikhushue.utils.AudioDownloadProgress { *; }
-keep class com.sabah.bikhushue.utils.UserProgressBackupManager { *; }

# Ignore warnings from optional transitive modules
-dontwarn androidx.room.paging.**
-dontwarn com.google.errorprone.annotations.**

