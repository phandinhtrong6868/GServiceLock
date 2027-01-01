package com.trong.sysguard

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager

class AppLockService : AccessibilityService() {
    companion object {
        @Volatile var isRunning = false
    }

    private var wm: WindowManager? = null
    private var overlayView: LockOverlayView? = null
    private var overlayPkg: String? = null
    private val unlockedPkgs = HashSet<String>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    unlockedPkgs.clear()
                    removeOverlay()
                }
                Intent.ACTION_USER_PRESENT -> {
                    val topPkg = rootInActiveWindow?.packageName?.toString() ?: return
                    checkAndLock(topPkg)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, f, Context.RECEIVER_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(screenReceiver, f)
    }

    private fun isKeyboard(pkg: String): Boolean {
        return try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.enabledInputMethodList.any { it.packageName == pkg }
        } catch (_: Exception) { false }
    }

    private fun isRealAppOrLauncher(pkg: String): Boolean {
        if (packageManager.getLaunchIntentForPackage(pkg) != null) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = packageManager.resolveActivity(home, 0)
        return res?.activityInfo?.packageName == pkg
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        checkAndLock(pkg)
    }

    private fun checkAndLock(pkg: String) {
        if (pkg == packageName || pkg == "com.android.systemui" || isKeyboard(pkg)) return

        if (overlayPkg != null && pkg != overlayPkg && isRealAppOrLauncher(pkg)) {
            removeOverlay()
        }

        if (!LockPrefs.hasLock(this)) return

        if (LockPrefs.isLocked(this, pkg)) {
            if (!unlockedPkgs.contains(pkg) && overlayPkg != pkg) {
                showOverlay(pkg)
            }
        } else if (LockPrefs.getRelockMode(this) == 1 && isRealAppOrLauncher(pkg)) {
            unlockedPkgs.clear()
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
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.TRANSLUCENT
        )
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
