package com.richomeless.lull;

/**
 * Privileged shell executor hosted in a Shizuku UserService process.
 *
 * exec() runs one shell command line and returns "exitCode\noutput",
 * with stderr merged into the output so failures are never silent.
 */
interface ILullService {
    String exec(String command) = 1;

    // Transaction code reserved by Shizuku for destroying the UserService.
    void destroy() = 16777114;
}
