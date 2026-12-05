package com.goldreplay.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private var balance = 100000.0
    private var btc = 0.0
    private var btcPrice = 97500.0
    private var ethPrice = 3400.0
    private var botOn = false
    private var lastPrices = mutableListOf<Double>()

    private lateinit var tvBalance: TextView
    private lateinit var tvBtc: TextView
    private lateinit var tvEth: TextView
    private lateinit var tvLog: TextView
    private lateinit var tvBot: TextView
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
            setBackgroundColor(0xFF0F1115.toInt())
        }

        fun makeTitle(text: String, size: Float, color: Int): TextView {
            return TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(color)
            }
        }

        fun makeBtn(text: String, color: Int, onClick: () -> Unit): Button {
            return Button(this).apply {
                this.text = text
                setBackgroundColor(color)
                setTextColor(0xFFFFFFFF.toInt())
                setOnClickListener { onClick() }
            }
        }

        root.addView(makeTitle("GOLD REPLAY", 26f, 0xFFFFD700.toInt()))
        root.addView(makeTitle("Paper Trading - เงินปลอม", 14f, 0xFFAAAAAA.toInt()))

        tvBalance = makeTitle("Balance: 100,000 ฿", 22f, 0xFFFFFFFF.toInt())
        tvBtc = makeTitle("BTC/USDT: 97,500", 18f, 0xFFFFFFFF.toInt())
        tvEth = makeTitle("ETH/USDT: 3,400", 18f, 0xFFFFFFFF.toInt())
        tvBot = makeTitle("Bot: OFF", 16f, 0xFFFF4444.toInt())
        tvLog = makeTitle("ประวัติ:\n", 14f, 0xFFFFFFFF.toInt())

        root.addView(tvBalance)
        root.addView(tvBtc)
        root.addView(tvEth)
        root.addView(tvBot)

        // --- SPOT ---
        root.addView(makeTitle("--- SPOT ---", 16f, 0xFFFFD700.toInt()))
        root.addView(makeBtn("ซื้อ BTC 0.01", 0xFF00AA00.toInt()) { buy() })
        root.addView(makeBtn("ขาย BTC 0.01", 0xFFAA0000.toInt()) { sell() })

        // --- OPTIONS ---
        root.addView(makeTitle("--- OPTIONS แทงขึ้น/ลง 1,000 ---", 16f, 0xFFFFD700.toInt()))
        root.addView(makeBtn("แทงขึ้น 📈", 0xFF00AA00.toInt()) { playOption(true) })
        root.addView(makeBtn("แทงลง 📉", 0xFFAA0000.toInt()) { playOption(false) })

        // --- BOT ---
        root.addView(makeTitle("--- BOT ---", 16f, 0xFFFFD700.toInt()))
        val btnBot = makeBtn("เปิด BOT 🤖", 0xFFFFD700.toInt()) {
            botOn = !botOn
            tvBot.text = if (botOn) "Bot: ON 🟢" else "Bot: OFF"
            addLog(if (botOn) "Bot เปิดแล้ว" else "Bot ปิดแล้ว")
        }
        root.addView(btnBot)
        root.addView(makeTitle("สูตร Bot: ขึ้น 3 ครั้งติด = ซื้อ / ลง 3 ครั้งติด = ขาย", 12f, 0xFFAAAAAA.toInt()))

        root.addView(tvLog)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        // ราคาวิ่งทุก 1 วิ
        val runnable = object : Runnable {
            override fun run() {
                tick()
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(runnable)
    }

    private fun tick() {
        val move = Random.nextDouble(-800.0, 800.0)
        btcPrice += move
        ethPrice += Random.nextDouble(-50.0, 50.0)
        lastPrices.add(btcPrice)
        if (lastPrices.size > 10) lastPrices.removeAt(0)
        updateUI()

        if (!botOn || lastPrices.size < 3) return
        val l = lastPrices.takeLast(3)
        if (l[0] < l[1] && l[1] < l[2]) buy(true)
        if (l[0] > l[1] && l[1] > l[2]) sell(true)
    }

    private fun buy(isBot: Boolean = false) {
        val cost = btcPrice * 0.01
        if (balance < cost) { addLog("เงินไม่พอ"); return }
        balance -= cost
        btc += 0.01
        addLog((if (isBot) "🤖 BOT " else "") + "ซื้อ BTC 0.01 @ ${btcPrice.toInt()}")
        updateUI()
    }

    private fun sell(isBot: Boolean = false) {
        if (btc < 
