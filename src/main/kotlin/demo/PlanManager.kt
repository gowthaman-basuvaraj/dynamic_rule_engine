package demo

import java.time.LocalTime

/**
 * Demonstrates how trading plans are created and managed.
 *
 * A Plan contains:
 * - Selected script
 * - Stocks to trade
 * - User configuration (parameter overrides)
 * - Guardrails (risk management)
 * - Execution schedule
 *
 * Key concepts:
 * - One plan per stock
 * - Index selection auto-creates multiple plans
 * - User config overrides script defaults
 * - Each plan maintains independent state
 */
class PlanManager {

    private val plans = mutableListOf<TradingPlan>()
    private var planIdCounter = 1

    /**
     * Create a trading plan.
     *
     * If stocksOrIndex is an index (e.g., "NIFTY50"), creates plans for all constituents.
     */
    fun createPlan(
        scriptId: String,
        scriptSource: String,
        stocksOrIndex: String,
        userConfig: Map<String, Any> = emptyMap(),
        guardrails: Guardrails = Guardrails(),
        schedule: ExecutionSchedule = ExecutionSchedule.Interval(5)
    ): List<TradingPlan> {
        println("=== Creating Trading Plan ===")
        println("Script: $scriptId")
        println("Stocks/Index: $stocksOrIndex")
        println("User Config: $userConfig")
        println("Guardrails: $guardrails")
        println("Schedule: $schedule")

        // Resolve stocks
        val stocks = resolveStocks(stocksOrIndex)
        println("Resolved to ${stocks.size} stocks: $stocks")

        // Create one plan per stock
        val createdPlans = stocks.map { stock ->
            val plan = TradingPlan(
                id = planIdCounter++,
                scriptId = scriptId,
                scriptSource = scriptSource,
                stock = stock,
                exchange = "NSE",
                userConfig = userConfig,
                guardrails = guardrails,
                schedule = schedule,
                state = mutableMapOf(),
                active = true
            )
            plans.add(plan)
            plan
        }

        println("Created ${createdPlans.size} plans")
        println("=== Plan Creation Complete ===\n")

        return createdPlans
    }

    /**
     * Resolve stocks from index or list.
     *
     * In production, this would query database for index constituents.
     */
    private fun resolveStocks(stocksOrIndex: String): List<String> {
        return when (stocksOrIndex) {
            "NIFTY50" -> getNifty50Constituents()
            "BANKNIFTY" -> getBankNiftyConstituents()
            else -> stocksOrIndex.split(",").map { it.trim() }
        }
    }

    /**
     * Get NIFTY 50 constituents (simplified sample)
     */
    private fun getNifty50Constituents(): List<String> {
        return listOf(
            "RELIANCE", "TCS", "HDFCBANK", "INFY", "ICICIBANK",
            "HINDUNILVR", "ITC", "KOTAKBANK", "SBIN", "BHARTIARTL",
            "BAJFINANCE", "ASIANPAINT", "HCLTECH", "MARUTI", "AXISBANK"
            // ... (50 total in production)
        )
    }

    /**
     * Get Bank NIFTY constituents (simplified sample)
     */
    private fun getBankNiftyConstituents(): List<String> {
        return listOf(
            "HDFCBANK", "ICICIBANK", "KOTAKBANK", "SBIN", "AXISBANK",
            "INDUSINDBK", "BANDHANBNK", "FEDERALBNK", "IDFCFIRSTB", "PNB"
            // ... (12 total in production)
        )
    }

    /**
     * Get plans due for execution at current time
     */
    fun getPlansDueForExecution(): List<TradingPlan> {
        val now = LocalTime.now()

        return plans.filter { plan ->
            plan.active && plan.schedule.isDue(now)
        }
    }

    /**
     * Update plan state after execution
     */
    fun updatePlanState(planId: Int, newState: Map<String, Any?>) {
        val plan = plans.find { it.id == planId }
        plan?.let {
            it.state.clear()
            it.state.putAll(newState)
            println("Updated state for plan $planId")
        }
    }

    /**
     * Get all plans
     */
    fun getAllPlans(): List<TradingPlan> = plans.toList()

    /**
     * Activate/deactivate plan
     */
    fun togglePlan(planId: Int, active: Boolean) {
        plans.find { it.id == planId }?.active = active
    }
}

/**
 * Trading Plan data structure
 */
data class TradingPlan(
    val id: Int,
    val scriptId: String,
    val scriptSource: String,
    val stock: String,
    val exchange: String,
    val userConfig: Map<String, Any>,
    val guardrails: Guardrails,
    val schedule: ExecutionSchedule,
    val state: MutableMap<String, Any?>,
    var active: Boolean
)

/**
 * Guardrails for risk management
 */
data class Guardrails(
    val maxInvestmentPerStock: Double = 50000.0,  // Max ₹50k per stock
    val maxTotalInvestment: Double = 500000.0,    // Max ₹5L total
    val maxOpenPositions: Int = 10,               // Max 10 positions
    val stopLossPercent: Double = 5.0,            // 5% stop loss
    val takeProfitPercent: Double = 10.0          // 10% take profit
) {
    override fun toString(): String {
        return "Guardrails(maxPerStock=₹$maxInvestmentPerStock, " +
                "maxTotal=₹$maxTotalInvestment, " +
                "maxPositions=$maxOpenPositions, " +
                "stopLoss=${stopLossPercent}%, " +
                "takeProfit=${takeProfitPercent}%)"
    }
}

/**
 * Execution schedule
 */
sealed class ExecutionSchedule {
    /**
     * Execute every N minutes during market hours
     */
    data class Interval(val minutes: Int) : ExecutionSchedule() {
        override fun isDue(currentTime: LocalTime): Boolean {
            // Simplified: In production, check against last execution time
            val marketOpen = LocalTime.of(9, 20)
            val marketClose = LocalTime.of(15, 20)

            return currentTime.isAfter(marketOpen) &&
                    currentTime.isBefore(marketClose) &&
                    currentTime.minute % minutes == 0
        }

        override fun toString(): String = "Every $minutes minutes"
    }

    /**
     * Execute when price hits target
     */
    data class PriceTrigger(
        val targetPrice: Double,
        val condition: PriceCondition
    ) : ExecutionSchedule() {
        override fun isDue(currentTime: LocalTime): Boolean {
            // In production, check LTP from Redis cache
            return false
        }

        override fun toString(): String = "When price ${condition.symbol} ₹$targetPrice"
    }

    /**
     * Check if execution is due
     */
    abstract fun isDue(currentTime: LocalTime): Boolean
}

/**
 * Price condition for triggers
 */
enum class PriceCondition(val symbol: String) {
    ABOVE(">"),
    BELOW("<"),
    EQUALS("=")
}
