package com.spotopen.s23.service

import com.spotopen.s23.ISpotShellService
import kotlin.system.exitProcess

/**
 * Shizuku UserService (shell UID 2000 권한으로 1회성 pm grant 실행)
 */
class SpotShizukuUserService : ISpotShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun grantWriteSecureSettings(packageName: String): Boolean {
        return runCatching {
            val proc = ProcessBuilder(
                "pm",
                "grant",
                packageName,
                "android.permission.WRITE_SECURE_SETTINGS",
            ).redirectErrorStream(true).start()
            proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitFor() == 0
        }.getOrDefault(false)
    }
}
