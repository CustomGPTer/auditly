# Auditly — keep nothing special; Compose and AndroidX ship their own rules.
-dontwarn org.jetbrains.annotations.**
# Enum names are saved in settings and the encrypted timeline; keep them stable between versions.
-keepclassmembers enum uk.jj.auditly.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
# Shizuku (power mode): its process call is reached by reflection.
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
