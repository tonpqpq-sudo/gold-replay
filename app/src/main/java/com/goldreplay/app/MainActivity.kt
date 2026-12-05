    private fun sell(isBot: Boolean = false) {
        if (btc < 0.01) { addLog("ไม่มี BTC ให้ขาย"); return }
        btc -= 0.01
        balance += btcPrice * 0.01
        addLog((if (isBot) "🤖 BOT " else "") + "ขาย BTC 0.01 @ " + btcPrice.toInt())
        updateUI()
    }

    private fun playOption(vararg args: Any) {
        val first = args.firstOrNull()
        val up = when (first) {
            is Boolean -> first
            is String -> first.contains("ขึ้น") || first.contains("UP", true) || first.contains("CALL", true)
            else -> true
        }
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
