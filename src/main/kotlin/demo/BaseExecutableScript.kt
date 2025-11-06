package demo

import java.time.LocalDateTime

/**
 * Base class that all trading strategy scripts must extend.
 *
 * This abstract class provides:
 * - Common interface for all strategies
 * - Context object with market data and utilities
 * - Decision enum for BUY/SELL/HOLD
 * - State management contract
 */
abstract class BaseExecutableScript {

    /**
     * Main execution method called by the system.
     *
     * @param ctx Context object containing market data, stock info, and utilities
     * @return Decision (BUY, SELL, or HOLD)
     */
    abstract fun execute(ctx: Context): Decision

    /**
     * Get descriptions of configurable parameters.
     * Used by UI to show users what they can configure.
     *
     * @return Map of parameter names to descriptions
     */
    open fun getParameterDescriptions(): Map<String, String> = emptyMap()

    /**
     * Get strategy description for UI display
     */
    open fun getDescription(): String = "No description provided"

    /**
     * Get strategy version
     */
    open fun getVersion(): String = "1.0.0"
}

/**
 * Decision returned by strategy execution
 */
enum class Decision {
    BUY,    // Enter position / add to position
    SELL,   // Exit position / reduce position
    HOLD    // No action
}

/**
 * Context object passed to strategy during execution.
 * Contains all data and utilities needed by the strategy.
 */
data class Context(
    // Stock information
    val stock: String,
    val exchange: String,

    // Current market data
    val ltp: Double,                    // Last Traded Price
    val ltpTime: LocalDateTime,         // Time of last trade

    // Historical data builder
    val priceHistory: List<OHLCV>,      // Historical OHLCV data

    // Utilities
    val logger: Logger
) {
    /**
     * Build a BarSeries for TA4J indicators
     */
    fun buildBarSeries(barCount: Int): org.ta4j.core.BarSeries {
        // Implementation would create TA4J BarSeries from priceHistory
        // This is simplified for demo
        throw NotImplementedError("Demo only - see actual implementation in trade_boxer project")
    }

    /**
     * Log a message (stored to database)
     */
    fun log(message: String) {
        logger.log(message)
    }
}

/**
 * OHLCV (Open, High, Low, Close, Volume) data point
 */
data class OHLCV(
    val timestamp: LocalDateTime,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

/**
 * Simple logger interface
 */
interface Logger {
    fun log(message: String)
}

annotation class Config
