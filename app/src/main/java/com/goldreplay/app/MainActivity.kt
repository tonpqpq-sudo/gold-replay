package com.goldreplay.app

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
            setBackgroundColor(Color.parseColor("#0F1115"))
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
                setTextColor(Color.WHITE)
                setOnClickListener { onClick() }
            }
        }

        val gold = Color.parseColor("#FFD700")
        val white = Color.WHITE
        val green = Color.parseColor("#2E7D32")
        val red = Color.parseColor("#C62828")
        val blue = Color.parseColor("#1565C0")

        root.addView(makeTitle("GOLD REPLAY", 28f, gold))
        root.addView(makeTitle("Paper Trading", 14f, Color.GRAY))

        tvBalance = makeTitle("Balance: 100,000.00 | BTC: 0.00", 16f, white)
        tvBtc = makeTitle("BTC/USDT: 97,500", 16f, gold)
        tvEth = makeTitle("ETH/USDT: 3,400", 16f, gold)
        tvBot = makeTitle("Bot: OFF", 16f, Color.GRAY)
        tvLog = makeTitle("", 13f, Color.LTGRAY)

        root.addView(tvBalance)
        root.addView(tvBtc)
        root.addView(tvEth)
        root.addView(tvBot)

        root.addView(makeTitle("--- SPOT ---", 16f, gold))
        root.addView(makeBtn("ซื้อ BTC 0.01", green) { buy() })
        root.addView(makeBtn("ขาย BTC 0.01", red) { sell() })

        root.addView(makeTitle("--- OPTIONS (5 วิ) ---", 16f, gold))
        root.addView(makeBtn("แทงขึ้น", green) { playOption(true) })
        root.addView(makeBtn("แทงลง", red) { playOption(false) })

        root.addView(makeTitle("--- BOT ---", 16f, gold))
        val btnBot = makeBtn("เปิด/ปิด BOT", blue) {
            botOn = !botOn
            tvBot.text = if (botOn) "Bot: ON" else "Bot: OFF"
            addLog(if (botOn) "Bot เปิดแล้ว" else "Bot ปิดแล้ว")
        }
        root.addView(btnBot)
        root.addView(makeTitle("สูตร Bot: ขึ้น 3 ครั้งติด ซื้อ / ลง 3 ครั้งติด ขาย", 12f, Color.GRAY))

        root.addView(tvLog)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        val runnable = object : Runnable {
            override fun run() {
                tick()
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(runnable)
    }

    private fun tick() {
        btcPrice += Random.nextDouble(-800.0, 800.0)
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
        addLog((if (isBot) "🤖 BOT " else "") + "ซื้อ BTC 0.01 @ " + btcPrice.toInt())
        updateUI()
    }

    private fun sell(isBot: Boolean = false) {
        if (btc < 0.01) { addLog("ไม่มี BTC ให้ขาย"); return }
        btc -= 0.01
        balance += btcPrice * 0.01
        addLog((if (isBot) "🤖 BOT " else "") + "ขาย BTC 0.01 @ " + btcPrice.toInt())
        updateUI()
    }

    private fun playOption(up: Boolean) {
        val stake = 100.0
        if (balance < stake) { addLog("เงินไม่พอ"); return }
        balance -= stake
        val entry = btcPrice
        addLog("แทง" + (if (up) "ขึ้น" else "ลง") + " 100 @ " + entry.toInt() + " (รอ 5 วิ)")
        updateUI()
        handler.postDelayed({
            val win = if (up) btcPrice > entry else btcPrice < entry
            if (win) {
                balance += stake * 1.8
                addLog("ชนะ +80 (ราคา " + btcPrice.toInt() + ")")
            } else {
                addLog("แพ้ -100 (ราคา " + btcPrice.toInt() + ")")
            }
            updateUI()
        }, 5000)
    }

    private fun addLog(msg: String) {
        if (!::tvLog.isInitialized) return
        val old = tvLog.text.toString()
        val lines = (msg + "\n" + old).lines().take(15)
        tvLog.text = lines.joinToString("\n")
    }

    private fun updateUI() {
        tvBalance.text = "Balance: " + String.format("%,.2f", balance) + " | BTC: " + String.format("%.2f", btc)
        tvBtc.text = "BTC/USDT: " + String.format("%,.0f", btcPrice)
        tvEth.text = "ETH/USDT: " + String.format("%,.0f", ethPrice)
    }
}
