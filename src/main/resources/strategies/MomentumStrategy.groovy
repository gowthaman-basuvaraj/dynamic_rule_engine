import demo.BaseExecutableScript
import demo.Config
import demo.Context
import demo.Decision
import org.ta4j.core.*
import org.ta4j.core.indicators.*
import org.ta4j.core.indicators.helpers.ClosePriceIndicator
import org.ta4j.core.num.DecimalNum

import java.beans.Transient
import java.time.LocalDateTime

/**
 * Momentum-based trading strategy using Rate of Change (ROC) indicator
 *
 * This strategy:
 * - Buys when momentum exceeds buyThreshold
 * - Sells when momentum drops below sellThreshold or max holding period reached
 * - Maintains state across executions (multi-day positions)
 *
 * User-configurable parameters:
 * - lookbackPeriod: Days to calculate momentum (default: 14)
 * - buyThreshold: Momentum % to trigger buy (default: 0.6 = 60%)
 * - sellThreshold: Momentum % to trigger sell (default: -0.3 = -30%)
 * - maxHoldingDays: Max days to hold position (default: 20)
 */
class MomentumStrategy extends BaseExecutableScript {

    // ========================================
    // USER-CONFIGURABLE PARAMETERS
    // These can be overridden when creating a plan
    // ========================================

    @Config
    int lookbackPeriod = 14
    @Config
    double buyThreshold = 0.6      // 60% positive momentum
    @Config
    double sellThreshold = -0.3    // -30% negative momentum
    @Config
    int maxHoldingDays = 20

    // ========================================
    // TRANSIENT FIELDS (Not saved to database)
    // ========================================

    BarSeries series

    ROCIndicator roc

    // ========================================
    // STATE FIELDS (Persisted between executions)
    // ========================================

    Double entryPrice        // Price at which we entered position
    LocalDateTime entryTime  // When we entered the position
    Integer daysHeld         // Number of days position has been held
    String lastSignal        // Last signal generated for logging

    // ========================================
    // MAIN EXECUTION METHOD
    // ========================================

    @Override
    Decision execute(Context ctx) {
        log("=== Executing Momentum Strategy for ${ctx.stock} ===")
        log("Config: lookback=$lookbackPeriod, buy=$buyThreshold, sell=$sellThreshold")
        log("Current LTP: ${ctx.ltp}")

        // Build price history (lookbackPeriod * 2 for indicator warmup)
        series = ctx.buildBarSeries(lookbackPeriod * 2)

        if (series.barCount < lookbackPeriod) {
            log("Insufficient data: ${series.barCount} bars, need $lookbackPeriod")
            return Decision.HOLD
        }

        // Calculate momentum indicator
        roc = new ROCIndicator(new ClosePriceIndicator(series), lookbackPeriod)
        double momentum = roc.getValue(series.endIndex).doubleValue() / 100

        log("Current momentum: ${String.format('%.2f%%', momentum * 100)}")

        // Check if we're currently in a position
        if (entryPrice != null) {
            return handleExitLogic(ctx, momentum)
        } else {
            return handleEntryLogic(ctx, momentum)
        }
    }

    // ========================================
    // ENTRY LOGIC
    // ========================================

    private Decision handleEntryLogic(Context ctx, double momentum) {
        log("Not in position. Checking entry conditions...")

        if (momentum > buyThreshold) {
            // Strong positive momentum - BUY signal
            entryPrice = ctx.ltp
            entryTime = LocalDateTime.now()
            daysHeld = 0
            lastSignal = "BUY"

            log("✓ BUY SIGNAL: Momentum ${String.format('%.2f%%', momentum * 100)} > ${String.format('%.2f%%', buyThreshold * 100)}")
            log("Entry price: $entryPrice")

            return Decision.BUY
        }

        log("No entry signal. Momentum ${String.format('%.2f%%', momentum * 100)} <= threshold ${String.format('%.2f%%', buyThreshold * 100)}")
        return Decision.HOLD
    }

    // ========================================
    // EXIT LOGIC
    // ========================================

    private Decision handleExitLogic(Context ctx, double momentum) {
        daysHeld = daysHeld != null ? daysHeld + 1 : 1

        log("In position. Entry: $entryPrice, Current: ${ctx.ltp}, Days held: $daysHeld")

        double pnlPercent = ((ctx.ltp - entryPrice) / entryPrice) * 100
        log("Unrealized P&L: ${String.format('%.2f%%', pnlPercent)}")

        // Exit condition 1: Negative momentum
        if (momentum < sellThreshold) {
            String reason = "Momentum turned negative: ${String.format('%.2f%%', momentum * 100)}"
            return exitPosition(ctx, reason)
        }

        // Exit condition 2: Max holding period
        if (daysHeld > maxHoldingDays) {
            String reason = "Max holding period reached: $daysHeld days"
            return exitPosition(ctx, reason)
        }

        // Exit condition 3: Take profit at 10%
        if (pnlPercent > 10) {
            String reason = "Take profit: ${String.format('%.2f%%', pnlPercent)}"
            return exitPosition(ctx, reason)
        }

        // Exit condition 4: Stop loss at -5%
        if (pnlPercent < -5) {
            String reason = "Stop loss triggered: ${String.format('%.2f%%', pnlPercent)}"
            return exitPosition(ctx, reason)
        }

        log("Holding position. No exit conditions met.")
        return Decision.HOLD
    }

    // ========================================
    // HELPER METHODS
    // ========================================

    private Decision exitPosition(Context ctx, String reason) {
        double pnl = ctx.ltp - entryPrice
        double pnlPercent = (pnl / entryPrice) * 100

        log("✓ SELL SIGNAL: $reason")
        log("Exit price: ${ctx.ltp}, Entry price: $entryPrice")
        log("P&L: ${String.format('%.2f', pnl)} (${String.format('%.2f%%', pnlPercent)})")
        log("Holding period: $daysHeld days")

        // Clear state
        entryPrice = null
        entryTime = null
        daysHeld = null
        lastSignal = "SELL"

        return Decision.SELL
    }

    private void log(String message) {
        println("[MomentumStrategy] $message")
    }

    // ========================================
    // METADATA (Used by system for UI)
    // ========================================

    @Override
    Map<String, String> getParameterDescriptions() {
        return [
            "lookbackPeriod": "Number of days to calculate momentum (ROC indicator)",
            "buyThreshold": "Momentum % threshold to trigger buy (0.6 = 60%)",
            "sellThreshold": "Momentum % threshold to trigger sell (-0.3 = -30%)",
            "maxHoldingDays": "Maximum days to hold a position before force exit"
        ]
    }

    @Override
    String getDescription() {
        return "Momentum-based strategy using Rate of Change (ROC) indicator. " +
               "Buys on strong positive momentum, exits on negative momentum or max holding period."
    }

    @Override
    String getVersion() {
        return "1.0.0"
    }
}
