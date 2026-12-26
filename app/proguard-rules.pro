# Keep Room database, entities, DAOs, and KSP-generated implementations
-keep class id.terrafix.rtk.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep enums used with valueOf(...) across Settings, Geodesy, GNSS, Themes, Profiles
-keepclassmembers enum id.terrafix.rtk.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep WorkProfiles and JSON/CRS data classes
-keep class id.terrafix.rtk.ui.config.WorkProfile { *; }
-keep class id.terrafix.rtk.core.geodesy.** { *; }
-keep class id.terrafix.rtk.core.gnss.** { *; }
-keep class id.terrafix.rtk.core.update.** { *; }
-keep class id.terrafix.rtk.core.license.** { *; }

# Keep Coroutines & AndroidX DataStore internals
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
