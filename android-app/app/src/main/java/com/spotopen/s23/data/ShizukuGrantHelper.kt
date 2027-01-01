package com.spotopen.s23.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.spotopen.s23.ISpotShellService
import com.spotopen.s23.service.SpotShizukuUserService
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

object ShizukuGrantHelper {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQ_CODE_SHIZUKU = 4107

    private val mainHandler = Handler(Looper.getMainLooper())

    fun isShizukuInstalled(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun isShizukuRunning(): Boolean {
        return runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    }

    fun openOrInstallShizuku(context: Context) {
        if (isShizukuInstalled(context)) {
            val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            if (launch != null) {
                runCatching { context.startActivity(launch) }
                return
            }
        }
        val marketOpened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$SHIZUKU_PACKAGE")))
            true
        }.getOrDefault(false)
        if (!marketOpened) {
            runCatching {
                context.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE"),
                    ),
                )
            }
        }
    }

    fun grantWriteSecureViaShizuku(
        context: Context,
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        val appCtx = context.applicationContext
        if (SystemHeadsUpHelper.hasPermission(appCtx)) {
            SystemHeadsUpHelper.setUserSuppressEnabled(appCtx, true)
            onResult(
                true,
                SpotStrings.t(
                    appCtx,
                    "권한 확인 완료! 삼성 상단 팝업을 껐습니다",
                    "Permission granted! Samsung popups hidden",
                ),
            )
            return
        }
        if (!isShizukuRunning()) {
            onResult(
                false,
                SpotStrings.t(
                    appCtx,
                    "먼저 Shizuku 앱을 열고 '시작'을 눌러주세요",
                    "Open Shizuku and tap Start first",
                ),
            )
            return
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(false)) {
            onResult(
                false,
                SpotStrings.t(
                    appCtx,
                    "Shizuku 11 이상 버전이 필요합니다",
                    "Shizuku v11 or newer is required",
                ),
            )
            return
        }

        val currentGrant = runCatching { Shizuku.checkSelfPermission() }
            .getOrDefault(PackageManager.PERMISSION_DENIED)
        if (currentGrant == PackageManager.PERMISSION_GRANTED) {
            bindAndGrant(appCtx, onResult)
            return
        }

        var listener: Shizuku.OnRequestPermissionResultListener? = null
        listener = Shizuku.OnRequestPermissionResultListener { reqCode, grantResult ->
            if (reqCode != REQ_CODE_SHIZUKU) return@OnRequestPermissionResultListener
            listener?.let { runCatching { Shizuku.removeRequestPermissionResultListener(it) } }
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                bindAndGrant(appCtx, onResult)
            } else {
                mainHandler.post {
                    onResult(
                        false,
                        SpotStrings.t(
                            appCtx,
                            "Shizuku 권한 요청이 거부되었습니다",
                            "Shizuku permission request was denied",
                        ),
                    )
                }
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        val asked = runCatching {
            Shizuku.requestPermission(REQ_CODE_SHIZUKU)
            true
        }.getOrDefault(false)
        if (!asked) {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            onResult(
                false,
                SpotStrings.t(
                    appCtx,
                    "Shizuku 권한 창을 열지 못했습니다. Shizuku 상태를 확인해주세요",
                    "Could not prompt Shizuku permission. Check Shizuku status",
                ),
            )
        }
    }

    private fun bindAndGrant(
        appCtx: Context,
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        val versionCode = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appCtx.packageManager.getPackageInfo(
                    appCtx.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        }.getOrDefault(1)
        val isDebuggable = (appCtx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        val args = Shizuku.UserServiceArgs(
            ComponentName(appCtx.packageName, SpotShizukuUserService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("spot_shizuku")
            .debuggable(isDebuggable)
            .version(versionCode)

        val finished = AtomicBoolean(false)
        lateinit var conn: ServiceConnection

        val finishOnMain = { success: Boolean, msg: String ->
            if (finished.compareAndSet(false, true)) {
                runCatching { Shizuku.unbindUserService(args, conn, true) }
                mainHandler.post { onResult(success, msg) }
            }
        }

        val timeoutTask = Runnable {
            finishOnMain(
                false,
                SpotStrings.t(
                    appCtx,
                    "Shizuku 연결 시간이 초과되었습니다. 다시 시도해주세요",
                    "Shizuku connection timed out. Please try again",
                ),
            )
        }

        conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                mainHandler.removeCallbacks(timeoutTask)
                if (binder == null || !binder.pingBinder()) {
                    finishOnMain(
                        false,
                        SpotStrings.t(
                            appCtx,
                            "Shizuku 서비스에 연결하지 못했습니다",
                            "Failed to connect to Shizuku service",
                        ),
                    )
                    return
                }
                Thread {
                    val shellOk = runCatching {
                        val svc = ISpotShellService.Stub.asInterface(binder)
                        svc.grantWriteSecureSettings(appCtx.packageName)
                    }.getOrDefault(false)
                    val grantedNow = SystemHeadsUpHelper.hasPermission(appCtx)
                    if (grantedNow || shellOk) {
                        SystemHeadsUpHelper.setUserSuppressEnabled(appCtx, true)
                        finishOnMain(
                            true,
                            SpotStrings.t(
                                appCtx,
                                "권한 허용 완료! 삼성 상단 팝업을 껐습니다",
                                "Granted! Samsung heads-up popups hidden",
                            ),
                        )
                    } else {
                        finishOnMain(
                            false,
                            SpotStrings.t(
                                appCtx,
                                "권한 부여에 실패했습니다. PC ADB 방식을 이용해 주세요",
                                "Grant failed. Try PC ADB or manual settings",
                            ),
                        )
                    }
                }.start()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                mainHandler.removeCallbacks(timeoutTask)
            }
        }

        mainHandler.postDelayed(timeoutTask, 6500L)
        val bound = runCatching {
            Shizuku.bindUserService(args, conn)
            true
        }.getOrDefault(false)
        if (!bound) {
            mainHandler.removeCallbacks(timeoutTask)
            finishOnMain(
                false,
                SpotStrings.t(
                    appCtx,
                    "Shizuku 서비스를 시작하지 못했습니다",
                    "Could not start Shizuku service",
                ),
            )
        }
    }
}
