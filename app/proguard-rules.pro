# Lull ProGuard rules. Release builds are not currently published.
-keep class com.richomeless.lull.shizuku.LullUserService { *; }
-keep class com.richomeless.lull.ILullService { *; }

# R8: a bundled library references desktop-JDK keystore classes
# (sun.security.provider.JavaKeyStore$JKS) that do not exist on Android.
# That code path is never loaded at runtime; without this rule the
# release build fails in minifyReleaseWithR8 (Actions run #5).
-dontwarn sun.security.provider.**
