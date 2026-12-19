package com.richomeless.lull.data

/** How freely an app may run in the background. */
enum class BackgroundMode {
    /** RUN_ANY_IN_BACKGROUND ignored, off the battery whitelist. */
    REDUCED,

    /** System default app-op, off the battery whitelist. Android decides. */
    AUTO,

    /** System default app-op, on the battery whitelist. */
    UNRESTRICTED,
}

/** One installed app plus its current background policy. */
data class AppEntry(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    val mode: BackgroundMode,
    /** True when the UID is on the restrict-background blacklist. */
    val dataRestricted: Boolean,
    /** True when the UID is exempt from Data Saver (unrestricted-data whitelist). */
    val dataSaverExempt: Boolean,
    /** True when another installed app shares this UID. */
    val sharedUid: Boolean,
    /**
     * True when the battery whitelist entry is not a user entry (e.g. added
     * by the system). Such apps read as [BackgroundMode.UNRESTRICTED] but the
     * user may not be able to remove the exemption.
     */
    val whitelistedBySystem: Boolean,
) {
    val isRestricted: Boolean
        get() = mode == BackgroundMode.REDUCED || dataRestricted
}

/**
 * The full policy picture, read in bulk with four shell commands instead of
 * querying every app individually.
 */
data class BulkPolicy(
    /** Packages whose RUN_ANY_IN_BACKGROUND app-op is set to "ignore". */
    val runIgnoredPackages: Set<String>,
    /** Battery-whitelist entries: package -> entry type ("user", "system", …). */
    val batteryWhitelist: Map<String, String>,
    /** UIDs on the restrict-background blacklist. */
    val dataBlacklistUids: Set<Int>,
    /** UIDs on the restrict-background whitelist (Data Saver exemptions). */
    val dataWhitelistUids: Set<Int>,
) {
    fun modeFor(packageName: String): BackgroundMode = when {
        packageName in batteryWhitelist -> BackgroundMode.UNRESTRICTED
        packageName in runIgnoredPackages -> BackgroundMode.REDUCED
        else -> BackgroundMode.AUTO
    }

    fun whitelistedBySystem(packageName: String): Boolean {
        val type = batteryWhitelist[packageName] ?: return false
        return !type.equals("user", ignoreCase = true)
    }
}
