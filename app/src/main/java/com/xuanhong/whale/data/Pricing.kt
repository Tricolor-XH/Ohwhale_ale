package com.xuanhong.whale.data

import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * DeepSeek 官方计价（元 / 百万 tokens）。
 * 官方区分空闲/高峰：北京时间周一至周五（不含法定节假日）9:00-12:00、14:00-18:00 为高峰。
 * 法定节假日无法本地判断，节假日期间会按高峰价略有高估。
 * 价格可能调整，这里只是估算，准确账目以官方账单为准。
 */
object Pricing {

    private data class Rate(
        val hitFree: Double, val hitPeak: Double,
        val missFree: Double, val missPeak: Double,
        val outFree: Double, val outPeak: Double,
    )

    private val FLASH = Rate(0.02, 0.04, 1.0, 2.0, 4.0, 8.0)
    private val PRO = Rate(0.15, 0.30, 4.5, 9.0, 13.5, 27.0)

    /** 搜索按次计费，5 元 / 1000 次 */
    const val SEARCH_PER_CALL = 0.005

    private fun rateOf(model: String): Rate? {
        val m = model.lowercase()
        return when {
            m.contains("v4-pro") -> PRO
            m.contains("flash") -> FLASH
            else -> null
        }
    }

    fun isPeak(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val d = now.dayOfWeek
        if (d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY) return false
        val minutes = now.hour * 60 + now.minute
        return (minutes in 9 * 60 until 12 * 60) || (minutes in 14 * 60 until 18 * 60)
    }

    /** 按 token 数量估算费用（元）；非 DeepSeek 模型返回 0 */
    fun cost(model: String, prompt: Int, completion: Int, hit: Int): Double {
        val r = rateOf(model) ?: return 0.0
        val peak = isPeak()
        val hitPrice = if (peak) r.hitPeak else r.hitFree
        val missPrice = if (peak) r.missPeak else r.missFree
        val outPrice = if (peak) r.outPeak else r.outFree
        val miss = (prompt - hit).coerceAtLeast(0)
        return (hit * hitPrice + miss * missPrice + completion * outPrice) / 1_000_000.0
    }
}

data class Balance(
    val available: Boolean = false,
    val currency: String = "CNY",
    val total: Double = 0.0,
    val granted: Double = 0.0,
    val toppedUp: Double = 0.0,
)
