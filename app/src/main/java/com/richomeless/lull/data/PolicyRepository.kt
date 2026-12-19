package com.richomeless.lull.data

import android.content.Context
import android.content.pm.ApplicationInfo
import com.richomeless.lull.shizuku.ShellResult
import com.richomeless.lull.shizuku.ShizukuManager

/** A write that did not take effect; [message] carries the real shell output. */
class PolicyException(message: String) : Exception(message)

/**
 * Reads and writes background policy using Android's own shell commands,
 * executed in the privileged Shizuku shell:
 *
 * Reads (bulk, one command each):
 *  - `cmd appops query-op RUN_ANY_IN_BACKGROUND ignore`
 *  - `dumpsys deviceidle whitelist`
 *  - `cmd netpolicy list restrict-background-blacklist`
 *  - `cmd netpolicy list restrict-background-whitelist`
 *
 * Writes:
 *  - Reduced:      app-op ignore  + remove from battery whitelist
 *  - Auto:         app-op default + remove from battery whitelist
 *  - Unrestricted: app-op default + add to battery whitelist
 *  - Background data: add/remove the UID on the restrict-background blacklist
 *    (only affects metered networks).
 *
 * After every write the state is re-read and compared with the request. A
 * non-zero exit code is only tolerated when the desired state is nevertheless
 * in effect (for example removing a UID that was never blacklisted);
 * otherwise the real command output is surfaced via [PolicyException].
 */
class PolicyRepository(
    private val context: Context,
    private val shizuku: ShizukuManager,
) {
    companion object {
        private val PACKAGE_NAME = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
        private const val EXIT_MARKER = "__LULL_EXIT_"
    }

    // ------------------------------------------------------------------ reads

    suspend fun readBulkPolicy(): BulkPolicy {
        val ignored = shizuku.exec("cmd appops query-op RUN_ANY_IN_BACKGROUND ignore")
        val whitelist = shizuku.exec("dumpsys deviceidle whitelist")
        val blacklist = shizuku.exec("cmd netpolicy list restrict-background-blacklist")
        val dataWhitelist = shizuku.exec("cmd netpolicy list restrict-background-whitelist")

        listOf(
            "cmd appops query-op" to ignored,
            "dumpsys deviceidle whitelist" to whitelist,
            "cmd netpolicy list restrict-background-blacklist" to blacklist,
            "cmd netpolicy list restrict-background-whitelist" to dataWhitelist,
        ).firstOrNull { !it.second.isSuccess }?.let { (name, result) ->
            throw PolicyException("$name failed (exit ${result.exitCode}): ${result.output.trim()}")
        }

        return BulkPolicy(
            runIgnoredPackages = parseIgnoredPackages(ignored.output),
            batteryWhitelist = parseBatteryWhitelist(whitelist.output),
            dataBlacklistUids = parseUidList(blacklist.output),
            dataWhitelistUids = parseUidList(dataWhitelist.output),
        )
    }

    /** All installed apps (except Lull itself) merged with [policy]. */
    fun listApps(policy: BulkPolicy): List<AppEntry> {
        val pm = context.packageManager
        val installed = pm.getInstalledApplications(0)
            .filter { it.packageName != context.packageName }
        val uidCounts = installed.groupingBy { it.uid }.eachCount()
        return installed.map { info ->
            val isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
                info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
            AppEntry(
                packageName = info.packageName,
                label = info.loadLabel(pm).toString(),
                uid = info.uid,
                isSystem = isSystem,
                mode = policy.modeFor(info.packageName),
                dataRestricted = info.uid in policy.dataBlacklistUids,
                dataSaverExempt = info.uid in policy.dataWhitelistUids,
                sharedUid = (uidCounts[info.uid] ?: 0) > 1,
                whitelistedBySystem = policy.whitelistedBySystem(info.packageName),
            )
        }
    }

    suspend fun loadApps(): List<AppEntry> = listApps(readBulkPolicy())

    // ----------------------------------------------------------------- writes

    suspend fun setMode(packageName: String, mode: BackgroundMode) {
        val results = runCommands(modeCommands(packageName, mode))
        val policy = readBulkPolicy()
        val actual = policy.modeFor(packageName)
        if (actual != mode) {
            throw PolicyException(describeFailure(results, "mode is $actual, expected $mode"))
        }
    }

    suspend fun setDataRestricted(uid: Int, restricted: Boolean) {
        val results = runCommands(listOf(dataCommand(uid, restricted)))
        val policy = readBulkPolicy()
        val actual = uid in policy.dataBlacklistUids
        if (actual != restricted) {
            throw PolicyException(
                describeFailure(results, "background data restricted=$actual, expected $restricted")
            )
        }
    }

    /**
     * Apply a mode and/or data change to one app without the per-write
     * re-read; used by bulk actions, which verify once at the end instead.
     * Returns a failure description, or null on success.
     */
    suspend fun applyWithoutVerify(
        app: AppEntry,
        mode: BackgroundMode?,
        dataRestricted: Boolean?,
    ): String? {
        val commands = buildList {
            if (mode != null) addAll(modeCommands(app.packageName, mode))
            if (dataRestricted != null) add(dataCommand(app.uid, dataRestricted))
        }
        if (commands.isEmpty()) return null
        val results = runCommands(commands)
        val failed = results.filter { !it.isSuccess }
        return if (failed.isEmpty()) null else describeFailure(results, app.packageName)
    }

    private fun modeCommands(packageName: String, mode: BackgroundMode): List<String> {
        requireValidPackage(packageName)
        val appOp = when (mode) {
            BackgroundMode.REDUCED ->
                "cmd appops set $packageName RUN_ANY_IN_BACKGROUND ignore"
            // "default" (not "allow") hands the decision back to Android.
            BackgroundMode.AUTO, BackgroundMode.UNRESTRICTED ->
                "cmd appops set $packageName RUN_ANY_IN_BACKGROUND default"
        }
        val whitelist = when (mode) {
            BackgroundMode.UNRESTRICTED -> "dumpsys deviceidle whitelist +$packageName"
            BackgroundMode.REDUCED, BackgroundMode.AUTO ->
                "dumpsys deviceidle whitelist -$packageName"
        }
        return listOf(appOp, whitelist)
    }

    private fun dataCommand(uid: Int, restricted: Boolean): String =
        if (restricted) {
            "cmd netpolicy add restrict-background-blacklist $uid"
        } else {
            "cmd netpolicy remove restrict-background-blacklist $uid"
        }

    /**
     * Run several commands in one shell invocation, capturing each exit code
     * via markers so no failure is hidden by a later command succeeding.
     */
    private suspend fun runCommands(commands: List<String>): List<ShellResult> {
        val script = commands.mapIndexed { index, command ->
            "$command; echo $EXIT_MARKER$index:\$?"
        }.joinToString("; ")
        val combined = shizuku.exec(script)
        return parseCombined(commands.size, combined)
    }

    private fun parseCombined(count: Int, combined: ShellResult): List<ShellResult> {
        val markerRegex = Regex("""(?m)^$EXIT_MARKER(\d+):(-?\d+)\s*$""")
        val matches = markerRegex.findAll(combined.output).toList()
        if (matches.size != count) {
            // The script itself broke; report the whole thing as one failure.
            return listOf(
                ShellResult(
                    exitCode = if (combined.isSuccess) -1 else combined.exitCode,
                    output = combined.output,
                )
            )
        }
        return matches.mapIndexed { index, match ->
            val start = if (index == 0) 0 else matches[index - 1].range.last + 1
            ShellResult(
                exitCode = match.groupValues[2].toInt(),
                output = combined.output.substring(start, match.range.first).trim(),
            )
        }
    }

    private fun describeFailure(results: List<ShellResult>, context: String): String {
        val details = results
            .filter { !it.isSuccess }
            .joinToString("\n") { result ->
                val output = result.output.trim()
                if (output.isEmpty()) "exit ${result.exitCode}"
                else "exit ${result.exitCode}: $output"
            }
        return if (details.isEmpty()) context else "$context\n$details"
    }

    private fun requireValidPackage(packageName: String) {
        require(PACKAGE_NAME.matches(packageName)) { "Invalid package name: $packageName" }
    }

    // ---------------------------------------------------------------- parsing

    /**
     * `cmd appops query-op RUN_ANY_IN_BACKGROUND ignore` prints one package
     * name per line. Be liberal: take the first package-shaped token of each
     * line and ignore anything else.
     */
    internal fun parseIgnoredPackages(output: String): Set<String> =
        output.lineSequence()
            .mapNotNull { line ->
                line.trim().split(Regex("\\s+")).firstOrNull { PACKAGE_NAME.matches(it) }
            }
            .toSet()

    /**
     * `dumpsys deviceidle whitelist` prints "type,package,uid" lines, where
     * type distinguishes user-added entries from system ones.
     */
    internal fun parseBatteryWhitelist(output: String): Map<String, String> =
        output.lineSequence()
            .mapNotNull { line ->
                val parts = line.trim().split(",")
                if (parts.size >= 3 && PACKAGE_NAME.matches(parts[1].trim())) {
                    parts[1].trim() to parts[0].trim()
                } else {
                    null
                }
            }
            .toMap()

    /**
     * `cmd netpolicy list …` prints UIDs separated by spaces and/or newlines,
     * sometimes after a label. App UIDs start at 10000; anything smaller in
     * the output is not an app UID.
     */
    internal fun parseUidList(output: String): Set<Int> =
        Regex("\\d+").findAll(output)
            .mapNotNull { it.value.toIntOrNull() }
            .filter { it >= 10_000 }
            .toSet()
}
