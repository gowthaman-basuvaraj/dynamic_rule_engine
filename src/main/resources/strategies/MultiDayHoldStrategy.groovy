import demo.BaseExecutableScript
import demo.Config
import demo.Context
import demo.Decision
import org.ta4j.core.*
import org.ta4j.core.indicators.*
import org.ta4j.core.indicators.helpers.*
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Multi-Day Hold Strategy with State Management
 *
 * This strategy demonstrates advanced state management across multiple days:
 * - Enters position based on multiple indicator confirmation
 * - Tracks position across days with trailing stop-loss
 * - Implements tiered profit targets
 * - Maintains detailed execution history
 *
 * Key concept: State persists between executions, allowing complex multi-day logic
 */
class MultiDayHoldStrategy extends BaseExecutableScript {

    // ========================================
    // USER-CONFIGURABLE PARAMETERS
    // ========================================

    @Config
    int smaShortPeriod = 10
    @Config
    int smaLongPeriod = 20
    @Config
    int rsiPeriod = 14
    @Config
    double rsiOversold = 35.0
    @Config
    double rsiOverbought = 65.0

    // Profit targets (tiered)
    @Config
    double profitTarget1 = 3.0   // First target: 3%
    @Config
    double profitTarget2 = 5.0   // Second target: 5%
    @Config
    double profitTarget3 = 8.0   // Final target: 8%

    // Stop loss (trailing)
    @Config
    double initialStopLoss = 3.0  // Initial: -3%
    @Config
    double trailingStopLoss = 2.0 // Trail by 2% once in profit
    @Config
    int maxHoldingDays = 15

    // ========================================
    // TRANSIENT FIELDS
    // ========================================

    BarSeries series

    SMAIndicator smaShort

    SMAIndicator smaLong

    RSIIndicator rsi

    // ========================================
    // STATE FIELDS (Complex state management)
    // ========================================

    // Position tracking
    Double entryPrice
    LocalDateTime entryTime
    Integer executionsSinceEntry = 0

    // Profit tracking
    Double highestPrice
    Boolean target1Hit = false
    Boolean target2Hit = false
    Boolean target3Hit = false

    // Stop loss tracking
    Double currentStopLoss
    Boolean isTrailingStop = false

    // Execution history (stored as JSON)
    List<Map<String, Object>> executionHistory = []

    // ========================================
    // MAIN EXECUTION
    // ========================================

    @Override
    Decision execute(Context ctx) {
        log("=== Multi-Day Hold Strategy for ${ctx.stock} ===")
        log("Execution time: ${LocalDateTime.now()}")

        // Build indicators
        buildIndicators(ctx)

        if (series.barCount < smaLongPeriod) {
            log("Insufficient data: ${series.barCount} bars")
            return Decision.HOLD
        }

        // Get current indicator values
        double currentSmaShort = smaShort.getValue(series.endIndex).doubleValue()
        double currentSmaLong = smaLong.getValue(series.endIndex).doubleValue()
        double currentRSI = rsi.getValue(series.endIndex).doubleValue()

        log("Indicators: SMA-Short=${String.format('%.2f', currentSmaShort)}, " +
            "SMA-Long=${String.format('%.2f', currentSmaLong)}, " +
            "RSI=${String.format('%.2f', currentRSI)}")

        // Record execution
        recordExecution(ctx, currentSmaShort, currentSmaLong, currentRSI)

        // Decision logic
        if (entryPrice != null) {
            executionsSinceEntry++
            return evaluatePositionManagement(ctx, currentSmaShort, currentSmaLong, currentRSI)
        } else {
            return evaluateEntry(ctx, currentSmaShort, currentSmaLong, currentRSI)
        }
    }

    // ========================================
    // BUILD INDICATORS
    // ========================================

    private void buildIndicators(Context ctx) {
        series = ctx.buildBarSeries(smaLongPeriod * 3)

        ClosePriceIndicator closePrice = new ClosePriceIndicator(series)
        smaShort = new SMAIndicator(closePrice, smaShortPeriod)
        smaLong = new SMAIndicator(closePrice, smaLongPeriod)
        rsi = new RSIIndicator(closePrice, rsiPeriod)
    }

    // ========================================
    // ENTRY LOGIC (Multiple Confirmations)
    // ========================================

    private Decision evaluateEntry(Context ctx, double smaShort, double smaLong, double currentRSI) {
        log("Not in position. Checking entry conditions...")

        boolean goldenCross = smaShort > smaLong
        boolean rsiOversoldCondition = currentRSI < rsiOversold
        boolean priceAboveSma = ctx.ltp > smaShort

        log("Entry conditions: GoldenCross=$goldenCross, RSI-Oversold=$rsiOversoldCondition, Price>SMA=$priceAboveSma")

        // Require multiple confirmations
        if (goldenCross && (rsiOversoldCondition || priceAboveSma)) {
            // Initialize position
            entryPrice = ctx.ltp
            entryTime = LocalDateTime.now()
            executionsSinceEntry = 0
            highestPrice = ctx.ltp

            // Set initial stop loss
            currentStopLoss = entryPrice * (1 - initialStopLoss / 100)
            isTrailingStop = false

            // Reset profit targets
            target1Hit = false
            target2Hit = false
            target3Hit = false

            log("✓ BUY SIGNAL: Multiple confirmations")
            log("Entry: $entryPrice, Initial Stop: ${String.format('%.2f', currentStopLoss)}")

            return Decision.BUY
        }

        log("No entry signal. Waiting for confirmations.")
        return Decision.HOLD
    }

    // ========================================
    // POSITION MANAGEMENT (Tiered Exits)
    // ========================================

    private Decision evaluatePositionManagement(Context ctx, double smaShort, double smaLong, double currentRSI) {
        long daysHeld = ChronoUnit.DAYS.between(entryTime, LocalDateTime.now())
        double currentPnL = ((ctx.ltp - entryPrice) / entryPrice) * 100

        // Update highest price for trailing stop
        if (ctx.ltp > highestPrice) {
            highestPrice = ctx.ltp
        }

        log("Position: Entry=$entryPrice, Current=${ctx.ltp}, Highest=$highestPrice")
        log("Days held: $daysHeld, Executions since entry: $executionsSinceEntry")
        log("P&L: ${String.format('%.2f%%', currentPnL)}")

        // Check profit targets
        checkProfitTargets(currentPnL)

        // Update trailing stop if in profit
        updateTrailingStop(ctx, currentPnL)

        log("Stop loss: ${String.format('%.2f', currentStopLoss)} (Trailing: $isTrailingStop)")

        // Exit condition 1: Stop loss hit
        if (ctx.ltp < currentStopLoss) {
            return exitPosition(ctx, "Stop loss triggered: ${ctx.ltp} < ${String.format('%.2f', currentStopLoss)}")
        }

        // Exit condition 2: Max holding period
        if (daysHeld > maxHoldingDays) {
            return exitPosition(ctx, "Max holding period: $daysHeld days")
        }

        // Exit condition 3: RSI overbought with profit
        if (currentRSI > rsiOverbought && currentPnL > 2) {
            return exitPosition(ctx, "RSI overbought with profit: RSI=${String.format('%.2f', currentRSI)}, P&L=${String.format('%.2f%%', currentPnL)}")
        }

        // Exit condition 4: Death cross (short SMA crosses below long SMA)
        if (smaShort < smaLong && currentPnL > 0) {
            return exitPosition(ctx, "Death cross with profit")
        }

        // Exit condition 5: Final profit target hit
        if (target3Hit) {
            return exitPosition(ctx, "Final profit target achieved: ${String.format('%.2f%%', currentPnL)}")
        }

        log("Holding position. No exit conditions met.")
        return Decision.HOLD
    }

    // ========================================
    // PROFIT TARGET TRACKING
    // ========================================

    private void checkProfitTargets(double currentPnL) {
        if (!target1Hit && currentPnL >= profitTarget1) {
            target1Hit = true
            log("✓ PROFIT TARGET 1 HIT: ${String.format('%.2f%%', profitTarget1)}")
        }

        if (!target2Hit && currentPnL >= profitTarget2) {
            target2Hit = true
            log("✓ PROFIT TARGET 2 HIT: ${String.format('%.2f%%', profitTarget2)}")
        }

        if (!target3Hit && currentPnL >= profitTarget3) {
            target3Hit = true
            log("✓ PROFIT TARGET 3 HIT: ${String.format('%.2f%%', profitTarget3)}")
        }
    }

    // ========================================
    // TRAILING STOP LOSS
    // ========================================

    private void updateTrailingStop(Context ctx, double currentPnL) {
        // Activate trailing stop once in profit
        if (currentPnL > 0 && !isTrailingStop) {
            isTrailingStop = true
            log("Activated trailing stop loss")
        }

        if (isTrailingStop) {
            double trailingStopPrice = highestPrice * (1 - trailingStopLoss / 100)

            if (trailingStopPrice > currentStopLoss) {
                currentStopLoss = trailingStopPrice
                log("Updated trailing stop: ${String.format('%.2f', currentStopLoss)}")
            }
        }
    }

    // ========================================
    // EXIT & STATE RESET
    // ========================================

    private Decision exitPosition(Context ctx, String reason) {
        long daysHeld = ChronoUnit.DAYS.between(entryTime, LocalDateTime.now())
        double pnl = ctx.ltp - entryPrice
        double pnlPercent = (pnl / entryPrice) * 100

        log("✓ SELL SIGNAL: $reason")
        log("Exit: ${ctx.ltp}, Entry: $entryPrice")
        log("P&L: ${String.format('%.2f', pnl)} (${String.format('%.2f%%', pnlPercent)})")
        log("Holding period: $daysHeld days, Executions: $executionsSinceEntry")
        log("Highest price: $highestPrice")
        log("Targets hit: T1=$target1Hit, T2=$target2Hit, T3=$target3Hit")

        // Record exit in history
        recordExit(ctx, reason, pnlPercent, daysHeld)

        // Clear state
        entryPrice = null
        entryTime = null
        executionsSinceEntry = 0
        highestPrice = null
        currentStopLoss = null
        isTrailingStop = false
        target1Hit = false
        target2Hit = false
        target3Hit = false

        return Decision.SELL
    }

    // ========================================
    // EXECUTION HISTORY TRACKING
    // ========================================

    private void recordExecution(Context ctx, double smaShort, double smaLong, double currentRSI) {
        Map<String, Object> record = [
            timestamp: LocalDateTime.now().toString(),
            ltp: ctx.ltp,
            smaShort: smaShort,
            smaLong: smaLong,
            rsi: currentRSI,
            inPosition: entryPrice != null
        ]

        if (entryPrice != null) {
            record.pnlPercent = ((ctx.ltp - entryPrice) / entryPrice) * 100
        }

        executionHistory.add(record)

        // Keep only last 100 executions to avoid state bloat
        if (executionHistory.size() > 100) {
            executionHistory.remove(0)
        }
    }

    private void recordExit(Context ctx, String reason, double pnlPercent, long daysHeld) {
        Map<String, Object> exitRecord = [
            type: "EXIT",
            timestamp: LocalDateTime.now().toString(),
            reason: reason,
            entryPrice: entryPrice,
            exitPrice: ctx.ltp,
            pnlPercent: pnlPercent,
            daysHeld: daysHeld,
            executionCount: executionsSinceEntry,
            targetsHit: [target1Hit, target2Hit, target3Hit]
        ]

        executionHistory.add(exitRecord)
    }

    // ========================================
    // HELPER METHODS
    // ========================================

    private void log(String message) {
        println("[MultiDayHoldStrategy] $message")
    }

    // ========================================
    // METADATA
    // ========================================

    @Override
    Map<String, String> getParameterDescriptions() {
        return [
            "smaShortPeriod": "Short-term SMA period (default: 10)",
            "smaLongPeriod": "Long-term SMA period (default: 20)",
            "rsiPeriod": "RSI calculation period (default: 14)",
            "rsiOversold": "RSI oversold threshold for entry (default: 35)",
            "rsiOverbought": "RSI overbought threshold for exit (default: 65)",
            "profitTarget1": "First profit target % (default: 3%)",
            "profitTarget2": "Second profit target % (default: 5%)",
            "profitTarget3": "Final profit target % (default: 8%)",
            "initialStopLoss": "Initial stop loss % (default: 3%)",
            "trailingStopLoss": "Trailing stop loss % (default: 2%)",
            "maxHoldingDays": "Maximum holding period in days (default: 15)"
        ]
    }

    @Override
    String getDescription() {
        return "Advanced multi-day strategy with SMA crossover, RSI confirmation, " +
               "tiered profit targets, and trailing stop loss. " +
               "Demonstrates complex state management across executions."
    }

    @Override
    String getVersion() {
        return "1.0.0"
    }

    // ========================================
    // DEBUG/ANALYSIS METHODS
    // ========================================

    List<Map<String, Object>> getExecutionHistory() {
        return executionHistory
    }

    Map<String, Object> getCurrentState() {
        return [
            inPosition: entryPrice != null,
            entryPrice: entryPrice,
            entryTime: entryTime?.toString(),
            executionsSinceEntry: executionsSinceEntry,
            highestPrice: highestPrice,
            currentStopLoss: currentStopLoss,
            isTrailingStop: isTrailingStop,
            targetsHit: [target1Hit, target2Hit, target3Hit]
        ]
    }
}
