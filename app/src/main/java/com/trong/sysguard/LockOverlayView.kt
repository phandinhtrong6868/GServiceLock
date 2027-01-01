package com.trong.sysguard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.widget.*

class LockOverlayView(
    ctx: Context,
    private val purpose: Int,
    private val titleText: String,
    private val onSuccess: () -> Unit,
    private val onCancel: () -> Unit
) : LinearLayout(ctx) {

    private var usePattern = (purpose == 2) || (purpose == 0 && LockPrefs.getMode(ctx) == 1)
    private var pinBuf = ""
    private var firstEntry = ""

    private val tvSub: TextView
    private val tvDots: TextView
    private val pinBox: LinearLayout
    private val patView: PatternView
    private val btnSwitch: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.BLACK)
        isFocusable = true; isFocusableInTouchMode = true
        val pad = dp(24)
        setPadding(pad, dp(52), pad, dp(42))

        val tvTitle = TextView(ctx).apply {
            text = titleText; textSize = 20f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }
        tvSub = TextView(ctx).apply {
            textSize = 13f; setTextColor(Color.parseColor("#8fa0bc")); gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(16))
        }
        tvDots = TextView(ctx).apply {
            textSize = 26f; setTextColor(Color.parseColor("#00e699"))
            gravity = Gravity.CENTER; letterSpacing = 0.25f
            setPadding(0, dp(4), 0, dp(16))
        }

        pinBox = buildPinPad(ctx)
        patView = PatternView(ctx).apply {
            stealthFade = (purpose == 0)
            onComplete = { handlePattern(it) }
        }

        btnSwitch = makePill(ctx, "", "#1a2232", "#6cd3ff").apply {
            setOnClickListener {
                usePattern = !usePattern
                pinBuf = ""
                refreshMode()
            }
        }
        val btnExit = makePill(ctx, if (purpose == 0) "Về màn hình chính" else "Hủy bỏ", "#2a161b", "#ff7a87").apply {
            setOnClickListener { onCancel() }
        }

        addView(tvTitle)
        addView(tvSub)
        addView(tvDots)
        addView(pinBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(patView, LayoutParams(dp(270), dp(270)).apply { gravity = Gravity.CENTER })
        addView(btnSwitch, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })
        addView(btnExit, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        refreshMode()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun makePill(ctx: Context, txt: String, bg: String, fg: String) = TextView(ctx).apply {
        text = txt; textSize = 13f; setTextColor(Color.parseColor(fg))
        typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setPadding(dp(18), dp(10), dp(18), dp(10))
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bg)); cornerRadius = dp(20).toFloat()
        }
    }

    private fun buildPinPad(ctx: Context): LinearLayout {
        val box = LinearLayout(ctx).apply { orientation = VERTICAL; gravity = Gravity.CENTER }
        val rows = arrayOf(arrayOf("1","2","3"), arrayOf("4","5","6"), arrayOf("7","8","9"), arrayOf("⌫","0","OK"))
        for (r in rows) {
            val rl = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
            for (k in r) {
                val b = TextView(ctx).apply {
                    text = k; textSize = if (k == "OK") 16f else 22f
                    typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                    setTextColor(if (k == "OK") Color.parseColor("#00ffb0") else Color.WHITE)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(if (k == "OK") "#0d2a21" else "#161d2b"))
                        setStroke(dp(1), Color.parseColor(if (k == "OK") "#00e699" else "#2a3449"))
                    }
                    setOnClickListener {
                        it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onPinKey(k)
                    }
                    if (k == "⌫") {
                        setOnLongClickListener {
                            pinBuf = ""; updateDots(); true
                        }
                    }
                }
                rl.addView(b, LayoutParams(dp(70), dp(70)).apply { setMargins(dp(10), dp(7), dp(10), dp(7)) })
            }
            box.addView(rl)
        }
        return box
    }

    private fun refreshMode() {
        pinBox.visibility = if (usePattern) View.GONE else View.VISIBLE
        tvDots.visibility = if (usePattern) View.GONE else View.VISIBLE
        patView.visibility = if (usePattern) View.VISIBLE else View.GONE
        val canSwitch = purpose == 0 && LockPrefs.hasPin(context) && LockPrefs.hasPattern(context)
        btnSwitch.visibility = if (canSwitch) View.VISIBLE else View.GONE
        btnSwitch.text = if (usePattern) "Đổi sang Mã số (PIN)" else "Đổi sang Khóa hình"
        tvSub.setTextColor(Color.parseColor("#8fa0bc"))
        tvSub.text = when {
            purpose == 1 && firstEntry.isEmpty() -> "Nhập mã PIN mới (4 – 6 số) rồi bấm OK"
            purpose == 1 -> "Nhập lại mã PIN để xác nhận"
            purpose == 2 && firstEntry.isEmpty() -> "Vẽ hình mở khóa mới (ít nhất 4 điểm)"
            purpose == 2 -> "Vẽ lại hình một lần nữa để xác nhận"
            usePattern -> "Vẽ hình mở khóa (ẩn nét)"
            else -> "Nhập mã PIN (ẩn ký tự)"
        }
        updateDots()
    }

    private fun updateDots() {
        tvDots.animate().cancel()
        if (purpose == 0) {
            if (pinBuf.isEmpty()) {
                tvDots.text = "●"
                tvDots.alpha = 0f
            } else {
                tvDots.text = "●"
                tvDots.alpha = 1f
                tvDots.animate().alpha(0f).setDuration(240L).start()
            }
        } else {
            tvDots.alpha = 1f
            tvDots.text = if (pinBuf.isEmpty()) "○ ○ ○ ○" else "● ".repeat(pinBuf.length).trim()
        }
    }

    private fun showErr(msg: String) {
        tvSub.setTextColor(Color.parseColor("#ff5c6c"))
        tvSub.text = msg
        pinBuf = ""; updateDots()
    }

    private fun onPinKey(k: String) {
        when (k) {
            "⌫" -> if (pinBuf.isNotEmpty()) { pinBuf = pinBuf.dropLast(1); updateDots() }
            "OK" -> handlePinSubmit()
            else -> if (pinBuf.length < 6) {
                pinBuf += k; updateDots()
                if (purpose == 0) {
                    if (pinBuf.length >= 4 && LockPrefs.checkPin(context, pinBuf)) {
                        onSuccess()
                    } else if (pinBuf.length == 6) {
                        showErr("Sai mã PIN, thử lại!")
                    }
                }
            }
        }
    }

    private fun handlePinSubmit() {
        if (pinBuf.length < 4) { showErr("Mã PIN phải từ 4 đến 6 số"); return }
        if (purpose == 0) {
            if (LockPrefs.checkPin(context, pinBuf)) onSuccess()
            else showErr("Sai mã PIN, thử lại!")
        } else {
            if (firstEntry.isEmpty()) {
                firstEntry = pinBuf; pinBuf = ""; refreshMode()
            } else if (firstEntry == pinBuf) {
                LockPrefs.savePin(context, pinBuf); onSuccess()
            } else {
                firstEntry = ""; showErr("Hai lần nhập không khớp, làm lại!")
            }
        }
    }

    private fun handlePattern(pat: String) {
        val cnt = pat.split("-").size
        if (cnt < 4) { patView.showError(); showErr("Nối ít nhất 4 điểm!"); return }
        if (purpose == 0) {
            if (LockPrefs.checkPattern(context, pat)) onSuccess()
            else { patView.showError(); showErr("Sai hình mở khóa, thử lại!") }
        } else {
            if (firstEntry.isEmpty()) {
                firstEntry = pat; patView.clear(); refreshMode()
            } else if (firstEntry == pat) {
                LockPrefs.savePattern(context, pat); onSuccess()
            } else {
                firstEntry = ""; patView.showError(); showErr("Hai lần vẽ không khớp, vẽ lại!")
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onCancel(); return true
        }
        return super.dispatchKeyEvent(event)
    }
}
