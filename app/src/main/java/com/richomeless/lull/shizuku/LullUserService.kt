package com.richomeless.lull.shizuku

import android.content.Context
import com.richomeless.lull.ILullService
import kotlin.system.exitProcess

/**
 * Runs inside the privileged Shizuku UserService process (shell or root uid,
 * depending on how Shizuku itself was started).
 *
 * Every command is executed through `sh -c` and reported back verbatim as
 * "exitCode\noutput" with stderr merged into the output, so the app can show
 * the real failure instead of swallowing it.
 */
class LullUserService() : ILullService.Stub() {

    // Shizuku may instantiate the service with a Context constructor.
    constructor(context: Context) : this()

    override fun exec(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            // Drain output before waiting so a chatty command cannot deadlock
            // on a full pipe buffer.
            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()
            "$exitCode\n$output"
        } catch (e: Exception) {
            "-1\n${e.javaClass.simpleName}: ${e.message}"
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
