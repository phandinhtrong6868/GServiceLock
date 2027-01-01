package com.trong.sysguard

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

class PatternView(ctx: Context) : View(ctx) {
    var onComplete: ((String) -> Unit)? = null
    private val selected = ArrayList<Int>()
    private val pts = Array(9) { PointF() }
    private var curX = 0f
    private var curY = 0f
    private var drawing = false
    private var isError = false
    private var hitRadius = 0f

    private val pRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.parseColor("#33415c")
    }
    private val pDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = Color.parseColor("#7f8fa8")
    }
    private val pActive = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = Color.parseColor("#00e699")
    }
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#8800e699")
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val d = resources.displayMetrics.density
        val def = (260 * d).toInt()
        val w = resolveSize(def, wSpec)
        val h = resolveSize(def, hSpec)
        val s = min(w, h)
        setMeasuredDimension(s, s)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val cell = min(w, h) / 3f
        hitRadius = cell * 0.34f
        for (i in 0 until 9) {
            pts[i].set((i % 3) * cell + cell / 2f, (i / 3) * cell + cell / 2f)
        }
    }

    fun showError() {
        isError = true; invalidate()
        postDelayed({ clear() }, 550)
    }

    fun clear() {
        selected.clear(); drawing = false; isError = false; invalidate()
    }

    private fun hitIndex(x: Float, y: Float): Int {
        for (i in 0 until 9) if (hypot((x - pts[i].x).toDouble(), (y - pts[i].y).toDouble()) <= hitRadius) return i
        return -1
    }

    private fun addDot(idx: Int) {
        if (idx < 0 || selected.contains(idx)) return
        if (selected.isNotEmpty()) {
            val prev = selected.last()
            val r1 = prev / 3; val c1 = prev % 3; val r2 = idx / 3; val c2 = idx % 3
            if ((r1 + r2) % 2 == 0 && (c1 + c2) % 2 == 0) {
                val mid = ((r1 + r2) / 2) * 3 + (c1 + c2) / 2
                if (!selected.contains(mid)) selected.add(mid)
            }
        }
        selected.add(idx)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                selected.clear(); isError = false; drawing = true
                curX = e.x; curY = e.y
                addDot(hitIndex(e.x, e.y)); invalidate(); return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!drawing) return false
                curX = e.x; curY = e.y
                addDot(hitIndex(e.x, e.y)); invalidate(); return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!drawing) return false
                drawing = false; invalidate()
                if (selected.isNotEmpty()) onComplete?.invoke(selected.joinToString("-"))
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        val mainCol = if (isError) Color.parseColor("#ff4d5e") else Color.parseColor("#00e699")
        val lineCol = if (isError) Color.parseColor("#88ff4d5e") else Color.parseColor("#8800e699")
        pActive.color = mainCol; pLine.color = lineCol

        if (selected.isNotEmpty()) {
            val path = Path()
            path.moveTo(pts[selected[0]].x, pts[selected[0]].y)
            for (i in 1 until selected.size) path.lineTo(pts[selected[i]].x, pts[selected[i]].y)
            if (drawing) path.lineTo(curX, curY)
            c.drawPath(path, pLine)
        }
        val d = resources.displayMetrics.density
        for (i in 0 until 9) {
            val act = selected.contains(i)
            pRing.color = if (act) mainCol else Color.parseColor("#2d384f")
            c.drawCircle(pts[i].x, pts[i].y, 24 * d, pRing)
            c.drawCircle(pts[i].x, pts[i].y, (if (act) 9 else 6) * d, if (act) pActive else pDot)
        }
    }
}
