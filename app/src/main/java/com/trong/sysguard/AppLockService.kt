package com.trong.sysguard

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager

class AppLockService : AccessibilityService() {
    companion object {
        @Volatile var isRunning = false
    }

    private var wm: WindowManager? = null
    private var overlayView: LockOverlayView? = null
    private var overlayPkg: String? = null
    private val unlockedPkgs = HashSet<String>()
    private val launcherPkgs = HashSet<String>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    unlockedPkgs.clear()
                    removeOverlay()
                }
                Intent.ACTION_USER_PRESENT -> {
                    val topPkg = getTopAppPkg() ?: return
                    checkAndLock(topPkg)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        loadLaunchers()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, f, Context.RECEIVER_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(screenReceiver, f)
    }

    private fun loadLaunchers() {
        launcherPkgs.clear()
        try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            for (ri in packageManager.queryIntentActivities(i, 0)) {
                ri.activityInfo?.packageName?.let { launcherPkgs.add(it) }
            }
        } catch (_: Exception) {}
    }

    private fun isKeyboard(pkg: String): Boolean {
        return try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.enabledInputMethodList.any { it.packageName == pkg }
        } catch (_: Exception) { false }
    }

    private fun isRealAppOrLauncher(pkg: String): Boolean {
        if (launcherPkgs.contains(pkg)) return true
        return packageManager.getLaunchIntentForPackage(pkg) != null
    }

    private fun getTopAppPkg(): String? {
        var bestPkg: String? = null
        var bestLayer = Int.MIN_VALUE
        try {
            val wins = windows
            if (wins != null) {
                for (w in wins) {
                    if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                    val p = w.root?.packageName?.toString() ?: continue
                    if (p == packageName || p == "com.android.systemui" || isKeyboard(p)) continue
                    if (w.layer >= bestLayer) {
                        bestLayer = w.layer
                        bestPkg = p
                    }
                }
            }
        } catch (_: Exception) {}
        if (bestPkg != null) return bestPkg
        val r = rootInActiveWindow?.packageName?.toString()
        if (!r.isNullOrEmpty() && r != packageName && r != "com.android.systemui" && !isKeyboard(r)) {
            return r
        }
        return null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val et = event.eventType
        if (et != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            et != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return

        val evPkg = event.packageName?.toString().orEmpty()
        val evCls = event.className?.toString().orEmpty()

        // Vuot len Da nhiem (Recents) la xoa mo khoa lien
        if (evPkg == "com.android.systemui" &&
            (evCls.contains("recents", true) || evCls.contains("overview", true))) {
            if (LockPrefs.getRelockMode(this) == 1) unlockedPkgs.clear()
            removeOverlay()
            return
        }

        if (et == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            evPkg.isNotEmpty() && evPkg != packageName &&
            evPkg != "com.android.systemui" && !isKeyboard(evPkg) &&
            isRealAppOrLauncher(evPkg)) {
            checkAndLock(evPkg)
            return
        }

        val topPkg = getTopAppPkg()
        if (topPkg != null) checkAndLock(topPkg)
    }

    private fun checkAndLock(pkg: String) {
        if (pkg == packageName || pkg == "com.android.systemui" || isKeyboard(pkg)) return

        val isReal = isRealAppOrLauncher(pkg)
        if (overlayPkg != null && pkg != overlayPkg && isReal) {
            removeOverlay()
        }

        // Che do Thoat app khoa ngay: roi khoi app cu la khoa lai lien ke ca doi sang app khac
        if (LockPrefs.getRelockMode(this) == 1 && isReal) {
            unlockedPkgs.retainAll(setOf(pkg))
        }

        if (!LockPrefs.hasLock(this)) return

        if (LockPrefs.isLocked(this, pkg)) {
            if (!unlockedPkgs.contains(pkg) && overlayPkg != pkg) {
                showOverlay(pkg)
            }
        }
    }

    private fun showOverlay(pkg: String) {
        if (!Settings.canDrawOverlays(this)) return
        removeOverlay()
        val appName = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) { "Ứng dụng" }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.OPAQUE
        ).apply {
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val view = LockOverlayView(
            ctx = this,
            purpose = 0,
            titleText = "Mở khóa $appName",
            onSuccess = {
                unlockedPkgs.add(pkg)
                removeOverlay()
            },
            onCancel = {
                removeOverlay()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        )
        try {
            wm?.addView(view, lp)
            overlayView = view
            overlayPkg = pkg
        } catch (_: Exception) {}
    }

    private fun removeOverlay() {
        overlayView?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        overlayView = null
        overlayPkg = null
    }

    override fun onInterrupt() { removeOverlay() }

    override fun onDestroy() {
        isRunning = false
        removeOverlay()
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
