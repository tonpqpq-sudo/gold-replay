package com.goldreplay.app

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class Candle(val t: Long, val o: Double, val h: Double, val l: Double, val c: Double)

class Position(
    val id: Int,
    val isBuy: Boolean,
    val lot: Double,
    val openPrice: Double,
    val sl: Double,
    val tp: Double
)

class ChartView(context: Context) : View(context) {
    var candles: List<Candle> = emptyList()
    var bid = 0.0
    var ask = 0.0
    var lines: List<Pair<Double, Int>> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val timeFmt = SimpleDateFormat("dd HH:mm", Locale.US)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.parseColor("#131722"))
        if (candles.isEmpty()) return

        val axisW = 62f * d
        val botH = 20f * d
        val cw = w - axisW
        val ch = h - botH

        var maxP = candles[0].h
        var minP = candles[0].l
        for (c in candles) {
            if (c.h > maxP) maxP = c.h
            if (c.l < minP) minP = c.l
        }
        if (ask > maxP) maxP = ask
        if (bid < minP) minP = bid
        var range = maxP - minP
        if (range < 0.5) range = 0.5
        val pad = range * 0.08
        val top = maxP + pad
        val span = range + 2 * pad

        fun yOf(p: Double): Float = ((top - p) / span * ch).toFloat()

        paint.style = Paint.Style.FILL
        paint.textSize = 11f * d
        for (i in 0..4) {
            val gy = ch * i / 4f
            paint.color = Color.parseColor("#2A2E39")
            paint.strokeWidth = 1f
            canvas.drawLine(0f, gy, cw, gy, paint)
            val price = top - span * i / 4.0
            paint.color = Color.LTGRAY
            canvas.drawText(String.format(Locale.US, "%.2f", price), cw + 4f * d, gy + 4f * d, paint)
        }

        val n = candles.size
        val slot = cw / n.toFloat()
        val bodyW = slot * 0.7f
        val upColor = Color.parseColor("#26A69A")
        val downColor = Color.parseColor("#EF5350")
        for (i in 0 until n) {
            val c = candles[i]
            val x = i * slot + slot / 2f
            paint.color = if (c.c >= c.o) upColor else downColor
            paint.strokeWidth = maxOf(1f, d)
            canvas.drawLine(x, yOf(c.h), x, yOf(c.l), paint)
            val yo = yOf(c.o)
            var yc = yOf(c.c)
            if (Math.abs(yo - yc) < 1f) yc = yo + 1f
            canvas.drawRect(x - bodyW / 2f, minOf(yo, yc), x + bodyW / 2f, maxOf(yo, yc), paint)
        }

        fun hline(price: Double, color: Int) {
            val y = yOf(price)
            paint.color = color
            paint.strokeWidth = d
            canvas.drawLine(0f, y, cw, y, paint)
            canvas.drawRect(cw, y - 8f * d, w, y + 8f * d, paint)
            paint.color = Color.WHITE
            paint.textSize = 10f * d
            canvas.drawText(String.format(Locale.US, "%.2f", price), cw + 3f * d, y + 4f * d, paint)
        }
        for (ln in lines) hline(ln.first, ln.second)
        hline(ask, Color.parseColor("#EF5350"))
        hline(bid, Color.parseColor("#2962FF"))

        paint.color = Color.LTGRAY
        paint.textSize = 10f * d
        for (k in 0..3) {
            val i = (n - 1) * k / 3
            var x = i * slot
            if (x > cw - 70f * d) x = cw - 70f * d
            canvas.drawText(timeFmt.format(Date(candles[i].t * 1000L)), x, h - 5f * d, paint)
        }
    }
}

class MainActivity : Activity() {

    private var m1: List<Candle> = emptyList()
    private var srcName = ""
    private var idx = 0
    private var sec = 0.0
    private var tf = 5
    private var speed = 1
    private var playing = false
    private var spread = 0.22
    private var startBalance = 100.0
    private var balance = 100.0
    private var visible = 60
    private var nextId = 1
    private val positions = mutableListOf<Position>()
    private val closed = mutableListOf<String>()
    private val LOT_OZ = 100.0
    private val LEVERAGE = 100.0

    private val tfList = listOf(1, 5, 15, 30, 60)
    private val speedList = listOf(1, 5, 15, 60, 300)
    private val spreadList = listOf(0.0, 0.10, 0.22, 0.30, 0.50, 1.00)
    private val balanceList = listOf(100.0, 1000.0, 10000.0)

    private lateinit var chart: ChartView
    private lateinit var tvStatus: TextView
    private lateinit var tvPrice: TextView
    private lateinit var tvAcc: TextView
    private lateinit var tvHist: TextView
    private lateinit var btnPlay: Button
    private lateinit var btnSpeed: Button
    private lateinit var btnSpread: Button
    private lateinit var btnBalance: Button
    private lateinit var btnSell: Button
    private lateinit var btnBuy: Button
    private lateinit var etLot: EditText
    private lateinit var etSl: EditText
    private lateinit var etTp: EditText
    private lateinit var posBox: LinearLayout
    private val tfButtons = HashMap<Int, Button>()
    private val posTexts = HashMap<Int, TextView>()
    private var posSig = "x"
    private val handler = Handler(Looper.getMainLooper())

    private val cBg = Color.parseColor("#0F1115")
    private val cGold = Color.parseColor("#FFD700")
    private val cGreen = Color.parseColor("#2E7D32")
    private val cRed = Color.parseColor("#C62828")
    private val cGray = Color.parseColor("#363A45")
    private val cBlue = Color.parseColor("#2962FF")

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun tv(text: String, size: Float, color: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        return t
    }

    private fun btn(text: String, color: Int, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setAllCaps(false)
        b.setBackgroundColor(color)
        b.setTextColor(Color.WHITE)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun row(): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    private fun addW(parent: LinearLayout, v: View) {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(dp(2), dp(2), dp(2), dp(2))
        parent.addView(v, lp)
    }

    private fun edit(hint: String, def: String): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(def)
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(Color.GRAY)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        e.textSize = 14f
        return e
    }

    private fun num(e: EditText, d: Double): Double = e.text.toString().toDoubleOrNull() ?: d

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun signed(v: Double): String = (if (v >= 0) "+" else "") + fmt(v)

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private fun tfName(m: Int): String = if (m >= 60) "H" + (m / 60) else "M" + m

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(10), dp(36), dp(10), dp(24))
        root.setBackgroundColor(cBg)

        root.addView(tv("GOLD REPLAY  XAUUSD", 20f, cGold))
        tvStatus = tv("", 12f, Color.GRAY)
        root.addView(tvStatus)
        tvPrice = tv("", 14f, Color.WHITE)
        root.addView(tvPrice)

        chart = ChartView(this)
        root.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380)))

        val rowTf = row()
        for (m in tfList) {
            val b = btn(tfName(m), cGray) {
                tf = m
                updateTfButtons()
                refresh()
            }
            tfButtons[m] = b
            addW(rowTf, b)
        }
        root.addView(rowTf)

        val rowCtl = row()
        btnPlay = btn("▶ เล่น", cBlue) {
            if (m1.isEmpty()) {
                toast("ยังไม่มีข้อมูลราคา")
            } else {
                playing = !playing
                updatePlayBtn()
            }
        }
        addW(rowCtl, btnPlay)
        addW(rowCtl, btn("⏭ แท่งถัดไป", cGray) { nextBar() })
        btnSpeed = btn("ความเร็ว x1", cGray) {
            val i = speedList.indexOf(speed)
            speed = speedList[(i + 1) % speedList.size]
            btnSpeed.text = "ความเร็ว x" + speed
        }
        addW(rowCtl, btnSpeed)
        root.addView(rowCtl)

        val rowCtl2 = row()
        addW(rowCtl2, btn("ซูม -", cGray) {
            visible = minOf(200, visible + 20)
            refresh()
        })
        addW(rowCtl2, btn("ซูม +", cGray) {
            visible = maxOf(20, visible - 20)
            refresh()
        })
        btnSpread = btn("Spread 0.22", cGray) {
            val i = spreadList.indexOf(spread)
            spread = spreadList[(i + 1) % spreadList.size]
            btnSpread.text = "Spread " + fmt(spread)
            refresh()
        }
        addW(rowCtl2, btnSpread)
        root.addView(rowCtl2)

        val rowTrade = row()
        btnSell = btn("SELL", cRed) { openOrder(false) }
        btnBuy = btn("BUY", cGreen) { openOrder(true) }
        addW(rowTrade, btnSell)
        addW(rowTrade, btnBuy)
        root.addView(rowTrade)

        val rowIn = row()
        rowIn.addView(tv("Lot", 13f, Color.LTGRAY))
        etLot = edit("lot", "0.01")
        addW(rowIn, etLot)
        rowIn.addView(tv("SL", 13f, Color.LTGRAY))
        etSl = edit("0=ไม่ใช้", "0")
        addW(rowIn, etSl)
        rowIn.addView(tv("TP", 13f, Color.LTGRAY))
        etTp = edit("0=ไม่ใช้", "0")
        addW(rowIn, etTp)
        root.addView(rowIn)
        root.addView(tv("SL/TP = ระยะห่างจากราคาเข้า เป็นเหรียญต่อออนซ์ (เช่น 5 = 5 เหรียญ)", 11f, Color.GRAY))

        tvAcc = tv("", 13f, Color.WHITE)
        tvAcc.setPadding(0, dp(8), 0, dp(4))
        root.addView(tvAcc)

        root.addView(tv("--- ออเดอร์ที่เปิดอยู่ ---", 14f, cGold))
        posBox = LinearLayout(this)
        posBox.orientation = LinearLayout.VERTICAL
        root.addView(posBox)
        root.addView(btn("ปิดทั้งหมด", cGray) { closeAll() })

        val rowNew = row()
        btnBalance = btn("เงินเริ่ม 100", cGray) {
            val i = balanceList.indexOf(startBalance)
            startBalance = balanceList[(i + 1) % balanceList.size]
            btnBalance.text = "เงินเริ่ม " + startBalance.toInt()
        }
        addW(rowNew, btnBalance)
        addW(rowNew, btn("🎲 สุ่มกราฟใหม่", cBlue) {
            if (m1.isEmpty()) loadData() else randomStart()
        })
        root.addView(rowNew)
        root.addView(tv("เงินเริ่มจะมีผลตอนกด สุ่มกราฟใหม่", 11f, Color.GRAY))

        tvHist = tv("", 12f, Color.LTGRAY)
        tvHist.setPadding(0, dp(8), 0, 0)
        root.addView(tvHist)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(cBg)
        scroll.addView(root)
        setContentView(scroll)

        updateTfButtons()
        loadData()

        val ticker = object : Runnable {
            override fun run() {
                if (playing && m1.isNotEmpty()) {
                    var n = speed
                    while (n > 0) {
                        if (!stepOne()) break
                        n--
                    }
                    refresh()
                    updatePlayBtn()
                }
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(ticker)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }

    private fun updateTfButtons() {
        for ((m, b) in tfButtons) {
            b.setBackgroundColor(if (m == tf) cBlue else cGray)
        }
    }

    private fun updatePlayBtn() {
        btnPlay.text = if (playing) "⏸ หยุด" else "▶ เล่น"
    }

    // ---------- ข้อมูลราคา ----------

    private fun loadData() {
        tvStatus.text = "กำลังโหลดราคาทองจริง..."
        Thread {
            var result: List<Candle>? = null
            var used = ""
            var err = ""
            for (sym in listOf("XAUUSD=X", "GC=F")) {
                try {
                    val list = fetchYahoo(sym)
                    if (list.size > 1500) {
                        result = list
                        used = sym
                        break
                    }
                    err = sym + ": ข้อมูลน้อยเกินไป (" + list.size + ")"
                } catch (e: Exception) {
                    err = sym + ": " + e.message
                }
            }
            val finalResult = result
            val finalUsed = used
            val finalErr = err
            runOnUiThread {
                if (finalResult != null) {
                    m1 = finalResult
                    srcName = finalUsed
                    randomStart()
                } else {
                    tvStatus.text = "โหลดไม่สำเร็จ " + finalErr + "  (กด สุ่มกราฟใหม่ เพื่อลองอีกครั้ง)"
                }
            }
        }.start()
    }

    private fun fetchYahoo(sym: String): List<Candle> {
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/" + sym + "?interval=1m&range=7d")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        conn.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
        )
        val out = ArrayList<Candle>()
        try {
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val res = JSONObject(text).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val ts = res.getJSONArray("timestamp")
            val q = res.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
            val o = q.getJSONArray("open")
            val h = q.getJSONArray("high")
            val l = q.getJSONArray("low")
            val c = q.getJSONArray("close")
            for (i in 0 until ts.length()) {
                if (o.isNull(i) || h.isNull(i) || l.isNull(i) || c.isNull(i)) continue
                val ov = o.getDouble(i)
                val cv = c.getDouble(i)
                val hv = maxOf(h.getDouble(i), ov, cv)
                val lv = minOf(l.getDouble(i), ov, cv)
                out.add(Candle(ts.getLong(i), ov, hv, lv, cv))
            }
        } finally {
            conn.disconnect()
        }
        return out
    }

    private fun randomStart() {
        val n = m1.size
        val lo = minOf(2000, n / 3)
        val hi = n - 800
        idx = if (hi > lo) Random.nextInt(lo, hi) else lo
        sec = 0.0
        playing = false
        balance = startBalance
        positions.clear()
        closed.clear()
        updatePlayBtn()
        refresh()
    }

    // ---------- จำลองราคาภายในแท่ง 1 นาที ----------

    private fun lerp(a: Double, b: Double, f: Double): Double = a + (b - a) * f

    private fun pricePath(c: Candle, s: Double): Double {
        val bull = c.c >= c.o
        val p1 = if (bull) c.l else c.h
        val p2 = if (bull) c.h else c.l
        return if (s < 15.0) lerp(c.o, p1, s / 15.0)
        else if (s < 45.0) lerp(p1, p2, (s - 15.0) / 30.0)
        else lerp(p2, c.c, (s - 45.0) / 15.0)
    }

    private fun bid(): Double = if (m1.isEmpty()) 0.0 else pricePath(m1[idx], sec)

    private fun ask(): Double = bid() + spread

    private fun partial(): Candle {
        val c = m1[idx]
        val cur = pricePath(c, sec)
        val bull = c.c >= c.o
        val p1 = if (bull) c.l else c.h
        val p2 = if (bull) c.h else c.l
        var h = maxOf(c.o, cur)
        var l = minOf(c.o, cur)
        if (sec >= 15.0) {
            h = maxOf(h, p1)
            l = minOf(l, p1)
        }
        if (sec >= 45.0) {
            h = maxOf(h, p2)
            l = minOf(l, p2)
        }
        return Candle(c.t, c.o, h, l, cur)
    }

    private fun stepOne(): Boolean {
        sec += 1.0
        if (sec >= 60.0) {
            sec -= 60.0
            idx++
            if (idx >= m1.size - 1) {
                idx = m1.size - 1
                sec = 0.0
                playing = false
                toast("ข้อมูลหมดแล้ว กดสุ่มกราฟใหม่")
                return false
            }
        }
        checkOrders()
        return true
    }

    private fun nextBar() {
        if (m1.isEmpty()) return
        val bsec = tf * 60L
        val startBucket = (m1[idx].t + sec.toLong()) / bsec
        var guard = 0
        while (guard < tf * 60 + 120) {
            if (!stepOne()) break
            guard++
            if ((m1[idx].t + sec.toLong()) / bsec != startBucket) break
        }
        refresh()
    }

    private fun buildCandles(): List<Candle> {
        val bsec = tf * 60L
        val need = (visible + 2) * tf + tf
        val start = if (idx - need < 0) 0 else idx - need
        val out = ArrayList<Candle>()
        var curBucket = -1L
        var t0 = 0L
        var o = 0.0
        var h = 0.0
        var l = 0.0
        var c = 0.0
        for (j in start..idx) {
            val src = if (j == idx) partial() else m1[j]
            val bucket = src.t / bsec
            if (bucket != curBucket) {
                if (curBucket != -1L) out.add(Candle(t0, o, h, l, c))
                curBucket = bucket
                t0 = bucket * bsec
                o = src.o
                h = src.h
                l = src.l
                c = src.c
            } else {
                if (src.h > h) h = src.h
                if (src.l < l) l = src.l
                c = src.c
            }
        }
        out.add(Candle(t0, o, h, l, c))
        var res: List<Candle> = out
        if (res.size > 1 && start > 0) res = res.drop(1)
        if (res.size > visible) res = res.takeLast(visible)
        return res
    }

    // ---------- เทรด ----------

    private fun floating(p: Position, b: Double, a: Double): Double =
        if (p.isBuy) (b - p.openPrice) * p.lot * LOT_OZ else (p.openPrice - a) * p.lot * LOT_OZ

    private fun floatingTotal(): Double {
        val b = bid()
        val a = b + spread
        var s = 0.0
        for (p in positions) s += floating(p, b, a)
        return s
    }

    private fun marginUsed(): Double {
        var s = 0.0
        for (p in positions) s += p.openPrice * p.lot * LOT_OZ / LEVERAGE
        return s
    }

    private fun openOrder(isBuy: Boolean) {
        if (m1.isEmpty()) {
            toast("ยังไม่มีข้อมูลราคา")
            return
        }
        var lot = Math.round(num(etLot, 0.01) * 100.0).toDouble() / 100.0
        if (lot < 0.01) lot = 0.01
        val price = if (isBuy) ask() else bid()
        val need = price * lot * LOT_OZ / LEVERAGE
        val free = balance + floatingTotal() - marginUsed()
        if (need > free) {
            toast("Margin ไม่พอ ต้องใช้ " + fmt(need) + " เหลือ " + fmt(free))
            return
        }
        val slD = num(etSl, 0.0)
        val tpD = num(etTp, 0.0)
        val sl = if (slD > 0) (if (isBuy) price - slD else price + slD) else 0.0
        val tp = if (tpD > 0) (if (isBuy) price + tpD else price - tpD) else 0.0
        positions.add(Position(nextId, isBuy, lot, price, sl, tp))
        nextId++
        refresh()
    }

    private fun closePos(p: Position, price: Double, reason: String) {
        val profit =
            if (p.isBuy) (price - p.openPrice) * p.lot * LOT_OZ else (p.openPrice - price) * p.lot * LOT_OZ
        balance += profit
        positions.remove(p)
        closed.add(
            0,
            "#" + p.id + " " + (if (p.isBuy) "BUY " else "SELL ") + fmt(p.lot) + " " + reason + " " + signed(profit)
        )
        if (closed.size > 8) closed.removeAt(closed.size - 1)
    }

    private fun closeById(id: Int) {
        val b = bid()
        val a = b + spread
        for (p in positions.toList()) {
            if (p.id == id) closePos(p, if (p.isBuy) b else a, "ปิดเอง")
        }
        refresh()
    }

    private fun closeAll() {
        val b = bid()
        val a = b + spread
        for (p in positions.toList()) closePos(p, if (p.isBuy) b else a, "ปิดเอง")
        refresh()
    }

    private fun checkOrders() {
        if (positions.isEmpty()) return
        val b = bid()
        val a = b + spread
        for (p in positions.toList()) {
            if (p.isBuy) {
                if (p.sl > 0 && b <= p.sl) closePos(p, p.sl, "SL")
                else if (p.tp > 0 && b >= p.tp) closePos(p, p.tp, "TP")
            } else {
                if (p.sl > 0 && a >= p.sl) closePos(p, p.sl, "SL")
                else if (p.tp > 0 && a <= p.tp) closePos(p, p.tp, "TP")
            }
        }
        val m = marginUsed()
        if (m > 0) {
            val eq = balance + floatingTotal()
            if (eq / m * 100.0 < 50.0) {
                for (p in positions.toList()) closePos(p, if (p.isBuy) b else a, "StopOut")
                toast("Stop Out! margin ไม่พอ ปิดออเดอร์ทั้งหมด")
            }
        }
    }

    // ---------- แสดงผล ----------

    private fun rebuildPositions() {
        var sig = ""
        for (p in positions) sig += p.id.toString() + ","
        if (sig == posSig) return
        posSig = sig
        posBox.removeAllViews()
        posTexts.clear()
        for (p in positions) {
            val r = row()
            val t = tv("", 12f, Color.WHITE)
            posTexts[p.id] = t
            r.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val pid = p.id
            r.addView(btn("ปิด", cGray) { closeById(pid) })
            posBox.addView(r)
        }
    }

    private fun refresh() {
        if (m1.isEmpty()) return
        val b = bid()
        val a = b + spread
        val now = m1[idx].t + sec.toLong()
        tvStatus.text = srcName + "  " + SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date(now * 1000L)) +
            "  " + tfName(tf)
        tvPrice.text = "Bid " + fmt(b) + "   Ask " + fmt(a) + "   Spread " + fmt(spread)
        btnSell.text = "SELL\n" + fmt(b)
        btnBuy.text = "BUY\n" + fmt(a)

        val ls = ArrayList<Pair<Double, Int>>()
        for (p in positions) {
            ls.add(Pair(p.openPrice, if (p.isBuy) Color.parseColor("#42A5F5") else Color.parseColor("#FFA726")))
            if (p.sl > 0) ls.add(Pair(p.sl, Color.parseColor("#FF7043")))
            if (p.tp > 0) ls.add(Pair(p.tp, Color.parseColor("#66BB6A")))
        }
        chart.candles = buildCandles()
        chart.bid = b
        chart.ask = a
        chart.lines = ls
        chart.invalidate()

        rebuildPositions()
        for (p in positions) {
            val t = posTexts[p.id]
            if (t != null) {
                val pl = floating(p, b, a)
                t.text = "#" + p.id + " " + (if (p.isBuy) "BUY " else "SELL ") + fmt(p.lot) +
                    " @" + fmt(p.openPrice) + "  P/L " + signed(pl)
                t.setTextColor(if (pl >= 0) Color.parseColor("#66BB6A") else Color.parseColor("#EF5350"))
            }
        }

        val fl = floatingTotal()
        val eq = balance + fl
        val mu = marginUsed()
        var accText = "Balance " + fmt(balance) + "   Equity " + fmt(eq) + "\n" +
            "Floating " + signed(fl) + "   Margin " + fmt(mu) + "   Free " + fmt(eq - mu)
        if (mu > 0) accText += "   Level " + fmt(eq / mu * 100.0) + "%"
        tvAcc.text = accText

        tvHist.text = if (closed.isEmpty()) "" else "ประวัติ\n" + closed.joinToString("\n")
    }
}
