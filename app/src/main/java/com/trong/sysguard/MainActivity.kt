package com.trong.sysguard

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.*

data class AppItem(val pkg: String, val name: String, val icon: Drawable?, val isSys: Boolean)

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var btnOv: TextView
    private lateinit var btnAcc: TextView
    private lateinit var btnPin: TextView
    private lateinit var btnPat: TextView
    private lateinit var btnDef: TextView
    private lateinit var btnRelock: TextView
    private lateinit var edtSearch: EditText
    private lateinit var listView: ListView
    private lateinit var tabAll: TextView
    private lateinit var tabLocked: TextView
    private lateinit var tabSys: TextView

    private val allApps = ArrayList<AppItem>()
    private val shownApps = ArrayList<AppItem>()
    private var filterTab = 0 // 0: Thuong | 1: Dang khoa | 2: He thong
    private var selfUnlocked = false
    private var skipNextLock = false
    private var modalView: View? = null

    private lateinit var adapter: BaseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#0b0e14")

        root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0b0e14")) }
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(8))
        }

        val tvHdr = TextView(this).apply {
            text = "G-Service • Bảo vệ ứng dụng"; textSize = 16f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setPadding(dp(2), 0, 0, dp(8))
        }

        // Hang 1: Quyen he thong
        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnOv = makeBtn("1. Phủ màn hình") {
            skipNextLock = true
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btnAcc = makeBtn("2. Bật Trợ năng") {
            skipNextLock = true
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Tìm G-Service Protect để bật (nếu mờ hãy mở 'Cài đặt bị hạn chế')", Toast.LENGTH_LONG).show()
        }
        pRow.addView(btnOv, rowLp(0, 4))
        pRow.addView(btnAcc, rowLp(4, 0))

        // Hang 2: Cai dat PIN & Khoa hinh
        val sRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnPin = makeBtn("Đặt Mã PIN") { openModal(1, "Cài đặt Mã PIN") }
        btnPat = makeBtn("Đặt Khóa hình") { openModal(2, "Cài đặt Khóa hình") }
        sRow1.addView(btnPin, rowLp(0, 4))
        sRow1.addView(btnPat, rowLp(4, 0))

        // Hang 3: Che do mac dinh & Tu khoa lai
        val sRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnDef = makeBtn("Mặc định: PIN") {
            if (LockPrefs.hasPin(this) && LockPrefs.hasPattern(this)) {
                LockPrefs.setMode(this, if (LockPrefs.getMode(this) == 0) 1 else 0)
                refreshTop()
            } else Toast.makeText(this, "Hãy đặt đủ cả PIN lẫn Khóa hình để chuyển đổi", Toast.LENGTH_SHORT).show()
        }
        btnRelock = makeBtn("Khóa lại: Tắt màn") {
            LockPrefs.setRelockMode(this, if (LockPrefs.getRelockMode(this) == 0) 1 else 0)
            refreshTop()
        }
        sRow2.addView(btnDef, rowLp(0, 4))
        sRow2.addView(btnRelock, rowLp(4, 0))

        // O tim kiem
        edtSearch = EditText(this).apply {
            hint = "Tìm tên ứng dụng cần khóa..."
            setHintTextColor(Color.parseColor("#6d7b94"))
            setTextColor(Color.WHITE); textSize = 13f
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = cardBg("#141923", "#242c3d", 10)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { applyFilter() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }

        // 3 Tab loc
        val tRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabAll = makeBtn("App thường") { filterTab = 0; applyFilter() }
        tabLocked = makeBtn("Đang khóa") { filterTab = 1; applyFilter() }
        tabSys = makeBtn("Hệ thống") { filterTab = 2; applyFilter() }
        tRow.addView(tabAll, rowLp(0, 3))
        tRow.addView(tabLocked, rowLp(3, 3))
        tRow.addView(tabSys, rowLp(3, 0))

        adapter = object : BaseAdapter() {
            override fun getCount() = shownApps.size
            override fun getItem(p: Int) = shownApps[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, cv: View?, parent: ViewGroup?): View {
                val item = shownApps[p]
                val locked = LockPrefs.isLocked(this@MainActivity, item.pkg)
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(9), dp(10), dp(9))
                    background = cardBg(if (locked) "#0d221b" else "#141923", if (locked) "#00e699" else "#1f2737", 10)
                    setOnClickListener {
                        if (!LockPrefs.hasLock(this@MainActivity)) {
                            Toast.makeText(this@MainActivity, "Hãy đặt Mã PIN hoặc Khóa hình trước!", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        LockPrefs.toggleApp(this@MainActivity, item.pkg)
                        notifyDataSetChanged()
                        refreshTabs()
                    }
                }
                val iv = ImageView(this@MainActivity).apply { setImageDrawable(item.icon) }
                val info = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
                val tn = TextView(this@MainActivity).apply {
                    text = item.name; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                    maxLines = 1
                }
                val tp = TextView(this@MainActivity).apply {
                    text = item.pkg; textSize = 10f; setTextColor(Color.parseColor("#7f8fa8")); maxLines = 1
                }
                info.addView(tn); info.addView(tp)
                val badge = TextView(this@MainActivity).apply {
                    text = if (locked) "ĐÃ KHÓA" else "Mở"
                    textSize = 11f; typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor(if (locked) "#00ffb0" else "#8fa0bc"))
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    background = cardBg(if (locked) "#0f3829" else "#1c2433", if (locked) "#00e699" else "#2a3449", 16)
                }
                row.addView(iv, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) })
                row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(badge, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                val wrap = FrameLayout(this@MainActivity).apply { setPadding(0, dp(3), 0, dp(3)) }
                wrap.addView(row)
                return wrap
            }
        }

        listView = ListView(this).apply {
            divider = null; dividerHeight = 0; adapter = this@MainActivity.adapter
        }

        main.addView(tvHdr)
        main.addView(pRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        main.addView(sRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        main.addView(sRow2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        main.addView(edtSearch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        main.addView(tRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        main.addView(listView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(main)
        setContentView(root)
        loadAppsAsync()
    }

    override fun onResume() {
        super.onResume()
        refreshTop()
        if (LockPrefs.hasLock(this) && !selfUnlocked && modalView == null) {
            openModal(0, "Mở khóa G-Service")
        }
    }

    override fun onStop() {
        super.onStop()
        if (skipNextLock) skipNextLock = false else selfUnlocked = false
    }

    private fun openModal(purpose: Int, title: String) {
        closeModal()
        val v = LockOverlayView(
            ctx = this,
            purpose = purpose,
            titleText = title,
            onSuccess = {
                if (purpose == 0) selfUnlocked = true
                else {
                    selfUnlocked = true
                    Toast.makeText(this, "Đã lưu mật khẩu mới!", Toast.LENGTH_SHORT).show()
                }
                closeModal()
                refreshTop()
            },
            onCancel = {
                if (purpose == 0) finish() else closeModal()
            }
        )
        modalView = v
        root.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun closeModal() {
        modalView?.let { root.removeView(it) }
        modalView = null
    }

    private fun isAccEnabled(): Boolean {
        if (AppLockService.isRunning) return true
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.contains(packageName)
    }

    private fun refreshTop() {
        val ovOk = Settings.canDrawOverlays(this)
        val accOk = isAccEnabled()
        styleBtn(btnOv, if (ovOk) "1. Phủ màn: ĐÃ BẬT" else "1. Cấp Phủ màn hình", ovOk)
        styleBtn(btnAcc, if (accOk) "2. Trợ năng: ĐÃ BẬT" else "2. Bật Trợ năng", accOk)
        styleBtn(btnPin, if (LockPrefs.hasPin(this)) "Đổi Mã PIN ✓" else "Đặt Mã PIN", LockPrefs.hasPin(this))
        styleBtn(btnPat, if (LockPrefs.hasPattern(this)) "Đổi Khóa hình ✓" else "Đặt Khóa hình", LockPrefs.hasPattern(this))
        btnDef.text = "Mặc định: " + if (LockPrefs.getMode(this) == 0) "Mã PIN" else "Khóa hình"
        btnRelock.text = "Khóa lại: " + if (LockPrefs.getRelockMode(this) == 0) "Khi tắt màn" else "Thoát app ngay"
        refreshTabs()
    }

    private fun refreshTabs() {
        val cnt = LockPrefs.getLockedApps(this).size
        styleBtn(tabAll, "App thường", filterTab == 0)
        styleBtn(tabLocked, "Đang khóa ($cnt)", filterTab == 1)
        styleBtn(tabSys, "Hệ thống", filterTab == 2)
    }

    private fun loadAppsAsync() {
        Thread {
            val pm = packageManager
            val list = ArrayList<AppItem>()
            for (ai in pm.getInstalledApplications(0)) {
                if (ai.packageName == packageName) continue
                val launchable = pm.getLaunchIntentForPackage(ai.packageName) != null
                val impSys = ai.packageName == "com.android.settings" || ai.packageName.contains("packageinstaller")
                if (!launchable && !impSys) continue
                val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val label = try { pm.getApplicationLabel(ai).toString() } catch (_: Exception) { ai.packageName }
                val icon = try { pm.getApplicationIcon(ai) } catch (_: Exception) { null }
                list.add(AppItem(ai.packageName, label, icon, isSys))
            }
            list.sortWith(compareByDescending<AppItem> { LockPrefs.isLocked(this, it.pkg) }.thenBy { it.name.lowercase() })
            runOnUiThread {
                allApps.clear(); allApps.addAll(list); applyFilter()
            }
        }.start()
    }

    private fun applyFilter() {
        val q = edtSearch.text.toString().trim().lowercase()
        shownApps.clear()
        for (a in allApps) {
            val locked = LockPrefs.isLocked(this, a.pkg)
            val passTab = when (filterTab) {
                1 -> locked
                2 -> a.isSys
                else -> !a.isSys || locked
            }
            if (passTab && (q.isEmpty() || a.name.lowercase().contains(q) || a.pkg.lowercase().contains(q))) {
                shownApps.add(a)
            }
        }
        adapter.notifyDataSetChanged()
        refreshTabs()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rowLp(l: Int, r: Int) = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(l); rightMargin = dp(r) }
    private fun cardBg(fill: String, stroke: String, r: Int) = GradientDrawable().apply {
        setColor(Color.parseColor(fill)); setStroke(dp(1), Color.parseColor(stroke)); cornerRadius = dp(r).toFloat()
    }
    private fun makeBtn(txt: String, onClick: () -> Unit) = TextView(this).apply {
        text = txt; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#cfd8e8")); setPadding(dp(6), dp(9), dp(6), dp(9))
        background = cardBg("#141923", "#2a3449", 8); setOnClickListener { onClick() }
    }
    private fun styleBtn(tv: TextView, txt: String, on: Boolean) {
        tv.text = txt
        tv.setTextColor(Color.parseColor(if (on) "#00ffb0" else "#cfd8e8"))
        tv.background = cardBg(if (on) "#0d2a21" else "#141923", if (on) "#00e699" else "#2a3449", 8)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (modalView != null) { closeModal(); return }
        super.onBackPressed()
    }
}
