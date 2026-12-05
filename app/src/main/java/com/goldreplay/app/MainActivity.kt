package com.goldreplay.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.abs

data class Candle(val time: String, val open: Double, val high: Double, val low: Double, val close: Double)
data class TradeLog(val id: Int, val type: String, val lot: Double, val entry: Double, val exit: Double, val profit: Double, val result: String)

fun loadCandles(context: Context, timeframe: String): List<Candle> {
    val list = mutableListOf<Candle>()
    try {
        val input = context.assets.open("XAUUSD_${timeframe}.csv")
        val reader = BufferedReader(InputStreamReader(input))
        reader.readLine()
        var line: String?
        while (reader.readLine().also { line = it } != null) {
            val p = line!!.split(",")
            if (p.size >= 5) list.add(Candle(p[0], p[1].toDoubleOrNull() ?: 0.0, p[2].toDoubleOrNull() ?: 0.0, p[3].toDoubleOrNull() ?: 0.0, p[4].toDoubleOrNull() ?: 0.0))
        }
    } catch (e: Exception) {}
    if (list.isEmpty()) {
        val base = listOf(4132.0,4145.0,4162.0,4178.0,4180.0,4160.0,4168.0,4189.0,4202.0,4218.0,4208.0,4195.0,4205.0,4228.0,4242.0,4238.0,4222.0,4235.0,4255.0,4268.0,4278.0,4270.0,4260.0,4272.0,4288.0,4298.0,4305.0,4312.0,4308.0,4322.0,4338.0)
        base.forEachIndexed { i, c ->
            val o = if (i==0) c else base[i-1]
            list.add(Candle("แท่ง ${i+1}", o, maxOf(o,c)+2.0, minOf(o,c)-2.0, c))
        }
    }
    return list
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GoldReplayFinal() }
    }
}

@Composable
fun GoldReplayFinal() {
    val context = LocalContext.current
    var showSetup by remember { mutableStateOf(true) }
    var balance by remember { mutableDoubleStateOf(100.0) }
    var balanceInput by remember { mutableStateOf("100") }
    var leverage by remember { mutableIntStateOf(100) }
    var selectedLot by remember { mutableDoubleStateOf(0.01) }
    var timeframe by remember { mutableStateOf("D1") }
    var tpPoints by remember { mutableStateOf("50") }
    var slPoints by remember { mutableStateOf("30") }
    var useTPSL by remember { mutableStateOf(true) }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var currentBalance by remember { mutableDoubleStateOf(0.0) }
    var equity by remember { mutableDoubleStateOf(0.0) }
    var positionLot by remember { mutableDoubleStateOf(0.0) }
    var entryPrice by remember { mutableDoubleStateOf(0.0) }
    var tpPrice by remember { mutableDoubleStateOf(0.0) }
    var slPrice by remember { mutableDoubleStateOf(0.0) }
    var currentPrice by remember { mutableDoubleStateOf(4132.0) }
    var candleIndex by remember { mutableIntStateOf(0) }
    var usedMargin by remember { mutableDoubleStateOf(0.0) }
    var isAutoPlay by remember { mutableStateOf(false) }
    var autoSpeed by remember { mutableIntStateOf(800) }
    var history by remember { mutableStateOf<List<TradeLog>>(emptyList()) }
    var tradeCount by remember { mutableIntStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }

    fun calcMargin(lot: Double, price: Double, lev: Int) = (lot * 100 * price) / lev
    fun calcProfit() = if (positionLot == 0.0) 0.0 else (currentPrice - entryPrice) * positionLot * 100

    fun closeOrder(reason: String) {
        if (positionLot == 0.0) return
        val profit = calcProfit()
        currentBalance += profit
        equity = currentBalance
        tradeCount++
        history = history + TradeLog(tradeCount, if (positionLot > 0) "ซื้อ" else "ขาย", abs(positionLot), entryPrice, currentPrice, profit, if (profit >= 0) "ชนะ - $reason" else "แพ้ - $reason")
        positionLot = 0.0; usedMargin = 0.0; tpPrice = 0.0; slPrice = 0.0
    }

    fun nextCandle() {
        if (candleIndex < candles.size - 1) {
            candleIndex++
            currentPrice = candles[candleIndex].close
            if (positionLot != 0.0) {
                equity = currentBalance + calcProfit()
                if (useTPSL) {
                    if (positionLot > 0) {
                        if (currentPrice >= tpPrice) closeOrder("ชนกำไร")
                        else if (currentPrice <= slPrice) closeOrder("ชนขาดทุน")
                    } else {
                        if (currentPrice <= tpPrice) closeOrder("ชนกำไร")
                        else if (currentPrice >= slPrice) closeOrder("ชนขาดทุน")
                    }
                }
                if (positionLot != 0.0 && usedMargin > 0 && equity / usedMargin * 100 < 50) closeOrder("โดนล้างพอร์ต")
            }
        } else { isAutoPlay = false }
    }

    LaunchedEffect(isAutoPlay, autoSpeed) {
        while (isAutoPlay) { delay(autoSpeed.toLong()); nextCandle() }
    }

    if (showSetup) {
        Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
            Text("GOLD REPLAY V1.0", style = MaterialTheme.typography.headlineMedium)
            Text("ซ้อมเทรดทอง ย้อนหลัง 1 ปี กราฟจริง")
            Spacer(modifier = Modifier.height(12.dp))
            Text("1. เลือกเงินจำลอง 10 - 10,000 ดอลลาร์")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf(10.0, 50.0, 100.0, 500.0, 1000.0, 5000.0, 10000.0).forEach { amt ->
                    Button(onClick = { balance = amt; balanceInput = amt.toInt().toString() }, modifier = Modifier.padding(2.dp)) { Text("\$${amt.toInt()}") }
                }
            }
            OutlinedTextField(value = balanceInput, onValueChange = { balanceInput = it; it.toDoubleOrNull()?.let { v -> if (v in 10.0..10000.0) balance = v } }, label = { Text("ใส่เงินเอง 10-10000") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(10.dp))
            Text("2. เลือกเลเวอเรจ")
            Row { listOf(50,100,200,500,1000).forEach { lev -> Button(onClick = { leverage = lev }, modifier = Modifier.padding(2.dp)) { Text("1:$lev") } } }
            Spacer(modifier = Modifier.height(10.dp))
            Text("3. เลือกล็อต Lot")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf(0.01,0.02,0.05,0.10,0.20,0.50,1.00).forEach { lot -> Button(onClick = { selectedLot = lot }, modifier = Modifier.padding(2.dp)) { Text("$lot") } }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("4. ตั้งกำไร / ขาดทุน")
            Row {
                OutlinedTextField(value = tpPoints, onValueChange = { tpPoints = it }, label = { Text("กำไร TP (จุด)") }, modifier = Modifier.weight(1f).padding(2.dp))
                OutlinedTextField(value = slPoints, onValueChange = { slPoints = it }, label = { Text("ขาดทุน SL (จุด)") }, modifier = Modifier.weight(1f).padding(2.dp))
            }
            Row { Checkbox(checked = useTPSL, onCheckedChange = { useTPSL = it }); Text("เปิดใช้ กำไร/ขาดทุน อัตโนมัติ") }
            Spacer(modifier = Modifier.height(10.dp))
            Text("5. เลือกไทม์เฟรม")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("M1","M5","M15","M30","H1","H4","D1").forEach { tf -> Button(onClick = { timeframe = tf }, modifier = Modifier.padding(2.dp)) { Text(tf) } }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = {
                candles = loadCandles(context, timeframe)
                currentBalance = balance; equity = balance; candleIndex = 0; currentPrice = candles[0].close; history = emptyList(); tradeCount = 0; positionLot = 0.0; usedMargin = 0.0; showSetup = false
            }, modifier = Modifier.fillMaxWidth()) { Text("เริ่มเล่น - เงิน \$$balance | ล็อต $selectedLot | เลเวอเรจ 1:$leverage | $timeframe") }
        }
    } else {
        val profit = calcProfit()
        val wins = history.count { it.profit >= 0 }
        val totalProfit = history.sumOf { it.profit }
        val marginLevel = if (usedMargin > 0) equity / usedMargin * 100 else 0.0
        Column(modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
            Text("ทอง XAUUSD $timeframe | แท่งที่ ${candleIndex+1}/${candles.size}", style = MaterialTheme.typography.titleMedium)
            Text("ราคาปัจจุบัน: ${String.format("%.2f", currentPrice)} ดอลลาร์", style = MaterialTheme.typography.headlineSmall)
            Text("เงินคงเหลือ: \$${String.format("%.2f", currentBalance)}")
            Text("เงินในพอร์ต: \$${String.format("%.2f", equity)} | กำไรตอนนี้: \$${String.format("%.2f", profit)}")
            Text("เงินค้ำ: \$${String.format("%.2f", usedMargin)} | เงินว่าง: \$${String.format("%.2f", equity - usedMargin)} | ระดับเงินค้ำ: ${marginLevel.toInt()}%")
            if (positionLot != 0.0) Text("ออเดอร์: ${if (positionLot > 0) "ซื้อ" else "ขาย"} ${abs(positionLot)} ล็อต ที่ ${String.format("%.2f", entryPrice)} | กำไร ${String.format("%.2f", tpPrice)} | ขาดทุน ${String.format("%.2f", slPrice)}")
            Spacer(modifier = Modifier.height(8.dp))
            Text("กราฟแท่งเทียนจริง - เขียวขึ้น แดงลง")
            Canvas(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                val visible = candles.take(candleIndex + 1).takeLast(25)
                if (visible.isNotEmpty()) {
                    val maxP = visible.maxOf { it.high }
                    val minP = visible.minOf { it.low }
                    val range = (maxP - minP).takeIf { it > 0 } ?: 1.0
                    val w = size.width / 25f
                    visible.forEachIndexed { i, c ->
                        val x = i * w + w/2
                        val yHigh = ((maxP - c.high) / range * size.height).toFloat()
                        val yLow = ((maxP - c.low) / range * size.height).toFloat()
                        val yOpen = ((maxP - c.open) / range * size.height).toFloat()
                        val yClose = ((maxP - c.close) / range * size.height).toFloat()
                        val col = if (c.close >= c.open) Color(0xFF00C853) else Color(0xFFD50000)
                        drawLine(col, Offset(x, yHigh), Offset(x, yLow), strokeWidth = 2f)
                        drawRect(col, Offset(x - w/3, minOf(yOpen, yClose)), androidx.compose.ui.geometry.Size(w*0.66f, abs(yClose - yOpen).coerceAtLeast(2f)))
                    }
                    if (positionLot != 0.0 && useTPSL) {
                        val yTp = ((maxP - tpPrice) / range * size.height).toFloat()
                        val ySl = ((maxP - slPrice) / range * size.height).toFloat()
                        drawLine(Color.Blue, Offset(0f, yTp), Offset(size.width, yTp), strokeWidth = 3f)
                        drawLine(Color.Yellow, Offset(0f, ySl), Offset(size.width, ySl), strokeWidth = 3f)
                    }
                }
            }
            Text("เส้นน้ำเงิน = จุดทำกำไร | เส้นเหลือง = จุดตัดขาดทุน", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text("เปลี่ยนล็อตระหว่างเล่น")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf(0.01,0.02,0.05,0.10,0.20,0.50,1.00).forEach { lot -> Button(onClick = { selectedLot = lot }, modifier = Modifier.padding(2.dp)) { Text("$lot") } }
            }
            Row {
                Button(onClick = {
                    if (positionLot == 0.0) {
                        val m = calcMargin(selectedLot, currentPrice, leverage)
                        if (m <= equity) {
                            positionLot = selectedLot; entryPrice = currentPrice; usedMargin = m
                            val tp = tpPoints.toDoubleOrNull() ?: 50.0; val sl = slPoints.toDoubleOrNull() ?: 30.0
                            tpPrice = currentPrice + tp * 0.1; slPrice = currentPrice - sl * 0.1
                        }
                    }
                }, modifier = Modifier.weight(1f).padding(2.dp)) { Text("ซื้อ BUY") }
                Button(onClick = {
                    if (positionLot == 0.0) {
                        val m = calcMargin(selectedLot, currentPrice, leverage)
                        if (m <= equity) {
                            positionLot = -selectedLot; entryPrice = currentPrice; usedMargin = m
                            val tp = tpPoints.toDoubleOrNull() ?: 50.0; val sl = slPoints.toDoubleOrNull() ?: 30.0
                            tpPrice = currentPrice - tp * 0.1; slPrice = currentPrice + sl * 0.1
                        }
                    }
                }, modifier = Modifier.weight(1f).padding(2.dp)) { Text("ขาย SELL") }
            }
            Row {
                Button(onClick = { closeOrder("ปิดเอง") }, modifier = Modifier.weight(1f).padding(2.dp)) { Text("ปิดออเดอร์") }
                Button(onClick = { nextCandle() }, modifier = Modifier.weight(1f).padding(2.dp)) { Text("แท่งถัดไป >") }
            }
            Row {
                Button(onClick = { isAutoPlay = !isAutoPlay }, modifier = Modifier.weight(1f).padding(2.dp)) { Text(if (isAutoPlay) "หยุดเล่นอัตโนมัติ" else "▶ เล่นอัตโนมัติ") }
                Button(onClick = { autoSpeed = if (autoSpeed == 800) 400 else if (autoSpeed == 400) 150 else 800 }, modifier = Modifier.weight(1f).padding(2.dp)) { Text("ความเร็ว ${autoSpeed}ms") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                Button(onClick = { showHistory = !showHistory }, modifier = Modifier.weight(1f)) { Text(if (showHistory) "ซ่อนประวัติ" else "ดูประวัติ") }
                Button(onClick = { showSetup
