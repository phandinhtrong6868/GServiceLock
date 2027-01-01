package com.trong.sysguard

import android.content.Context
import java.security.MessageDigest

object LockPrefs {
    private const val PREF = "gservice_lock_prefs"
    private const val K_PIN = "pin_hash"
    private const val K_PAT = "pat_hash"
    private const val K_MODE = "lock_mode"     // 0: PIN | 1: Pattern
    private const val K_RELOCK = "relock_mode" // 0: Tat man hinh | 1: Thoat app khoa ngay
    private const val K_APPS = "locked_apps"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun sha256(s: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    fun hasPin(ctx: Context) = !sp(ctx).getString(K_PIN, null).isNullOrEmpty()
    fun hasPattern(ctx: Context) = !sp(ctx).getString(K_PAT, null).isNullOrEmpty()
    fun hasLock(ctx: Context) = hasPin(ctx) || hasPattern(ctx)

    fun savePin(ctx: Context, pin: String) {
        sp(ctx).edit().putString(K_PIN, sha256("P:$pin")).apply()
    }
    fun savePattern(ctx: Context, pat: String) {
        sp(ctx).edit().putString(K_PAT, sha256("G:$pat")).apply()
    }
    fun checkPin(ctx: Context, pin: String) = sp(ctx).getString(K_PIN, "") == sha256("P:$pin")
    fun checkPattern(ctx: Context, pat: String) = sp(ctx).getString(K_PAT, "") == sha256("G:$pat")

    fun getMode(ctx: Context): Int {
        val m = sp(ctx).getInt(K_MODE, 0)
        return when {
            m == 0 && hasPin(ctx) -> 0
            m == 1 && hasPattern(ctx) -> 1
            hasPin(ctx) -> 0
            else -> 1
        }
    }
    fun setMode(ctx: Context, m: Int) { sp(ctx).edit().putInt(K_MODE, m).apply() }

    fun getRelockMode(ctx: Context) = sp(ctx).getInt(K_RELOCK, 0)
    fun setRelockMode(ctx: Context, m: Int) { sp(ctx).edit().putInt(K_RELOCK, m).apply() }

    fun getLockedApps(ctx: Context): MutableSet<String> =
        HashSet(sp(ctx).getStringSet(K_APPS, emptySet()) ?: emptySet())

    fun isLocked(ctx: Context, pkg: String): Boolean =
        (sp(ctx).getStringSet(K_APPS, emptySet()) ?: emptySet()).contains(pkg)

    fun toggleApp(ctx: Context, pkg: String): Boolean {
        val set = getLockedApps(ctx)
        val nowLocked = if (set.contains(pkg)) { set.remove(pkg); false } else { set.add(pkg); true }
        sp(ctx).edit().putStringSet(K_APPS, set).apply()
        return nowLocked
    }
}
