import demo.BaseExecutableScript
import demo.Config
import demo.Context
import demo.Decision
import org.ta4j.core.*
import org.ta4j.core.indicators.*
import org.ta4j.core.indicators.helpers.ClosePriceIndicator
import java.time.LocalDateTime

/**
 * RSI (Relative Strength Index) based trading strategy
 *
 * Classic mean-reversion strategy using RSI:
 * - Buy when RSI drops below oversold threshold (stock is "cheap")
 * - Sell when RSI rises above overbought threshold (stock is "expensive")
 *
 * User-configurable parameters:
 * - rsiPeriod: Days to calculate RSI (default: 14)
 * - oversoldThreshold: RSI value to trigger buy (default: 30)
 * - overboughtThreshold: RSI value to trigger sell (default: 70)
 */
class RSIStrategy extends BaseExecutableScript {

    // ========================================
    // USER-CONFIGURABLE PARAMETERS
    // ========================================

    @Config
    int rsiPeriod = 14           // Standard RSI period
    @Config
    double oversoldThreshold = 30.0   // Buy when RSI < 30
    @Config
    double overboughtThreshold = 70.0 // Sell when RSI > 70
    @Config
    double stopLossPercent = 5.0      // Stop loss at -5%

    // ========================================
    // TRANSIENT FIELDS
    // ========================================


    BarSeries series


    RSIIndicator rsi

    // ========================================
    // STATE FIELDS (Persisted)
    // ========================================

    Double entryPrice
    Double entryRSI
    LocalDateTime entryTime
    Integer executionCount = 0

    // ========================================
    // MAIN EXECUTION
    // ========================================

    @Override
    Decision execute(Context ctx) {
        executionCount++

        log("=== RSI Strategy Execution #$executionCount for ${ctx.stock} ===")
        log("Config: period=$rsiPeriod, oversold=$oversoldThreshold, overbought=$overboughtThreshold")
        log("Current LTP: ${ctx.ltp}")

        // Build bar series
        series = ctx.buildBarSeries(rsiPeriod * 3) // Extra bars for indicator warmup

        if (series.barCount < rsiPeriod) {
            log("Insufficient data: ${series.barCount} bars, need $rsiPeriod")
            return Decision.HOLD
        }

        // Calculate RSI
        ClosePriceIndicator closePrice = new ClosePriceIndicator(series)
        rsi = new RSIIndicator(closePrice, rsiPeriod)

        double currentRSI = rsi.getValue(series.endIndex).doubleValue()
        log("Current RSI: ${String.format('%.2f', currentRSI)}")

        // Decision logic
        if (entryPrice != null) {
            return evaluateExit(ctx, currentRSI)
        } else {
            return evaluateEntry(ctx, currentRSI)
        }
    }

    // ========================================
    // ENTRY LOGIC
    // ========================================

    private Decision evaluateEntry(Context ctx, double currentRSI) {
        log("Not in position. Checking entry conditions...")

        // Buy when oversold
        if (currentRSI < oversoldThreshold) {
            entryPrice = ctx.ltp
            entryRSI = currentRSI
            entryTime = LocalDateTime.now()

            log("✓ BUY SIGNAL: RSI ${String.format('%.2f', currentRSI)} < $oversoldThreshold (OVERSOLD)")
            log("Entry price: $entryPrice, Entry RSI: ${String.format('%.2f', entryRSI)}")

            return Decision.BUY
        }

        log("No entry signal. RSI ${String.format('%.2f', currentRSI)} >= $oversoldThreshold")
        return Decision.HOLD
    }

    // ========================================
    // EXIT LOGIC
    // ========================================

    private Decision evaluateExit(Context ctx, double currentRSI) {
        log("In position. Entry: $entryPrice (RSI: ${String.format('%.2f', entryRSI)}), Current: ${ctx.ltp} (RSI: ${String.format('%.2f', currentRSI)})")

        double pnlPercent = ((ctx.ltp - entryPrice) / entryPrice) * 100
        log("Unrealized P&L: ${String.format('%.2f%%', pnlPercent)}")

        // Exit condition 1: RSI reached overbought (take profit)
        if (currentRSI > overboughtThreshold) {
            String reason = "RSI overbought: ${String.format('%.2f', currentRSI)} > $overboughtThreshold"
            return exitPosition(ctx, currentRSI, reason)
        }

        // Exit condition 2: Stop loss
        if (pnlPercent < -stopLossPercent) {
            String reason = "Stop loss: ${String.format('%.2f%%', pnlPercent)}"
            return exitPosition(ctx, currentRSI, reason)
        }

        // Exit condition 3: RSI back in neutral zone with profit (partial exit logic)
        if (currentRSI > 50 && pnlPercent > 3) {
            String reason = "RSI normalized with profit: RSI=${String.format('%.2f', currentRSI)}, P&L=${String.format('%.2f%%', pnlPercent)}"
            return exitPosition(ctx, currentRSI, reason)
        }

        log("Holding position. RSI: ${String.format('%.2f', currentRSI)}, P&L: ${String.format('%.2f%%', pnlPercent)}")
        return Decision.HOLD
    }

    // ========================================
    // HELPER METHODS
    // ========================================

    private Decision exitPosition(Context ctx, double currentRSI, String reason) {
        double pnl = ctx.ltp - entryPrice
        double pnlPercent = (pnl / entryPrice) * 100

        log("✓ SELL SIGNAL: $reason")
        log("Exit: ${ctx.ltp} (RSI: ${String.format('%.2f', currentRSI)})")
        log("Entry: $entryPrice (RSI: ${String.format('%.2f', entryRSI)})")
        log("P&L: ${String.format('%.2f', pnl)} (${String.format('%.2f%%', pnlPercent)})")

        // Clear state
        entryPrice = null
        entryRSI = null
        entryTime = null

        return Decision.SELL
    }

    private void log(String message) {
        println("[RSIStrategy] $message")
    }

    // ========================================
    // METADATA
    // ========================================

    @Override
    Map<String, String> getParameterDescriptions() {
        return [
            "rsiPeriod": "Number of periods for RSI calculation (standard: 14)",
            "oversoldThreshold": "RSI value below which stock is considered oversold (buy signal)",
            "overboughtThreshold": "RSI value above which stock is considered overbought (sell signal)",
            "stopLossPercent": "Maximum loss % before force exit"
        ]
    }

    @Override
    String getDescription() {
        return "Mean-reversion strategy using RSI indicator. " +
               "Buys when RSI indicates oversold conditions, " +
               "sells when RSI indicates overbought or profit target reached."
    }

    @Override
    String getVersion() {
        return "1.0.0"
    }
}
