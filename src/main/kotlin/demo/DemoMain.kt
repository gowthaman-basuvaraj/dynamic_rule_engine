package demo

import java.time.LocalDateTime

/**
 * Demo application showing how the Trade Boxer system works.
 *
 * This demo illustrates:
 * 1. Creating plans with user configurations
 * 2. Loading and executing Groovy scripts dynamically
 * 3. State persistence across executions
 * 4. Multiple plans for same script with different configs
 */
fun main() {
    println("""
        ╔════════════════════════════════════════════════════════════╗
        ║        Trade Boxer - Dynamic Trading System Demo          ║
        ║                                                            ║
        ║  Demonstrating:                                            ║
        ║  • Hot-loadable Groovy scripts                             ║
        ║  • Dynamic user configuration                              ║
        ║  • State persistence across executions                     ║
        ║  • Multi-stock plan creation                               ║
        ╚════════════════════════════════════════════════════════════╝
    """.trimIndent())
    println()

    // Initialize components
    val planManager = PlanManager()
    val scriptExecutor = ScriptExecutor()

    // Sample Groovy script (simplified Momentum strategy)
    val momentumScriptSource = """
        import demo.*

        class DemoMomentumStrategy extends BaseExecutableScript {
            // User-configurable
            int lookbackPeriod = 14
            double buyThreshold = 0.6

            // State
            Double entryPrice
            Integer executionCount = 0

            @Override
            Decision execute(Context ctx) {
                executionCount++

                println("Execution #" + executionCount + " for " + ctx.stock)
                println("Config: lookback=" + lookbackPeriod + ", threshold=" + buyThreshold)
                println("LTP: " + ctx.ltp)

                // Simplified logic
                if (entryPrice != null) {
                    double pnl = ((ctx.ltp - entryPrice) / entryPrice) * 100
                    println("In position. P&L: " + String.format("%.2f%%", pnl))

                    if (pnl > 5.0) {
                        println("Exit: Profit target hit")
                        entryPrice = null
                        return Decision.SELL
                    } else if (pnl < -3.0) {
                        println("Exit: Stop loss hit")
                        entryPrice = null
                        return Decision.SELL
                    }

                    return Decision.HOLD
                }

                // Simplified entry logic (normally would calculate real momentum)
                double simulatedMomentum = (ctx.ltp % 100) / 100.0

                if (simulatedMomentum > buyThreshold) {
                    entryPrice = ctx.ltp
                    println("Entry at: " + entryPrice)
                    return Decision.BUY
                }

                return Decision.HOLD
            }
        }
    """.trimIndent()

    // Scenario 1: Create plan for single stock
    println("═══ SCENARIO 1: Single Stock Plan ═══")
    val singleStockPlan = planManager.createPlan(
        scriptId = "momentum-v1",
        scriptSource = momentumScriptSource,
        stocksOrIndex = "RELIANCE",
        userConfig = mapOf(
            "lookbackPeriod" to 20,
            "buyThreshold" to 0.7
        ),
        guardrails = Guardrails(
            maxInvestmentPerStock = 100000.0,
            maxOpenPositions = 5
        ),
        schedule = ExecutionSchedule.Interval(5)
    )

    // Scenario 2: Create plans for multiple stocks from index
    println("\n═══ SCENARIO 2: Index-Based Multi-Plan Creation ═══")
    val indexPlans = planManager.createPlan(
        scriptId = "momentum-v1",
        scriptSource = momentumScriptSource,
        stocksOrIndex = "BANKNIFTY",
        userConfig = mapOf(
            "lookbackPeriod" to 10,
            "buyThreshold" to 0.5
        ),
        schedule = ExecutionSchedule.Interval(1)
    )

    // Scenario 3: Execute a plan (simulated execution)
    println("\n═══ SCENARIO 3: Script Execution with State Persistence ═══")

    val testPlan = singleStockPlan.first()

    // Execution 1: Initial state
    println("\n--- Execution #1 (Initial) ---")
    val context1 = createMockContext("RELIANCE", 2450.0)
    val result1 = scriptExecutor.executeScript(
        scriptSource = testPlan.scriptSource,
        scriptId = testPlan.scriptId,
        userConfig = testPlan.userConfig,
        savedState = null,  // No previous state
        context = context1
    )
    planManager.updatePlanState(testPlan.id, result1.newState)

    // Execution 2: State restored
    println("\n--- Execution #2 (State Restored) ---")
    val context2 = createMockContext("RELIANCE", 2500.0)
    val result2 = scriptExecutor.executeScript(
        scriptSource = testPlan.scriptSource,
        scriptId = testPlan.scriptId,
        userConfig = testPlan.userConfig,
        savedState = result1.newState,  // Restore state from execution 1
        context = context2
    )
    planManager.updatePlanState(testPlan.id, result2.newState)

    // Execution 3: State continues
    println("\n--- Execution #3 (Continued State) ---")
    val context3 = createMockContext("RELIANCE", 2575.0)  // Price increased 5%
    val result3 = scriptExecutor.executeScript(
        scriptSource = testPlan.scriptSource,
        scriptId = testPlan.scriptId,
        userConfig = testPlan.userConfig,
        savedState = result2.newState,  // Restore state from execution 2
        context = context3
    )

    // Scenario 4: Show different configs for same script
    println("\n═══ SCENARIO 4: Same Script, Different Configurations ═══")
    println("This demonstrates how one script can power multiple strategies")
    println()

    val aggressivePlan = TradingPlan(
        id = 100,
        scriptId = "momentum-v1",
        scriptSource = momentumScriptSource,
        stock = "TCS",
        exchange = "NSE",
        userConfig = mapOf(
            "lookbackPeriod" to 5,   // Short lookback
            "buyThreshold" to 0.4    // Lower threshold (more aggressive)
        ),
        guardrails = Guardrails(maxInvestmentPerStock = 25000.0),
        schedule = ExecutionSchedule.Interval(1),
        state = mutableMapOf(),
        active = true
    )

    val conservativePlan = TradingPlan(
        id = 101,
        scriptId = "momentum-v1",
        scriptSource = momentumScriptSource,
        stock = "TCS",
        exchange = "NSE",
        userConfig = mapOf(
            "lookbackPeriod" to 30,  // Long lookback
            "buyThreshold" to 0.8    // Higher threshold (more conservative)
        ),
        guardrails = Guardrails(maxInvestmentPerStock = 100000.0),
        schedule = ExecutionSchedule.Interval(15),
        state = mutableMapOf(),
        active = true
    )

    println("Aggressive Plan Config:")
    println("  lookbackPeriod: ${aggressivePlan.userConfig["lookbackPeriod"]}")
    println("  buyThreshold: ${aggressivePlan.userConfig["buyThreshold"]}")
    println("  Schedule: ${aggressivePlan.schedule}")
    println()

    println("Conservative Plan Config:")
    println("  lookbackPeriod: ${conservativePlan.userConfig["lookbackPeriod"]}")
    println("  buyThreshold: ${conservativePlan.userConfig["buyThreshold"]}")
    println("  Schedule: ${conservativePlan.schedule}")
    println()

    // Summary
    println("\n═══ SUMMARY ═══")
    println("Total Plans Created: ${planManager.getAllPlans().size}")
    println()
    println("Key Takeaways:")
    println("  ✓ Scripts stored as text, compiled at runtime")
    println("  ✓ User configs override script defaults")
    println("  ✓ State persists across executions")
    println("  ✓ One script → many strategies via configuration")
    println("  ✓ Index selection → auto-creates multiple plans")
    println("  ✓ Zero downtime for strategy updates")
    println()
    println("This is the power of 'Code as Configuration'")
    println()

    println("""
        ╔════════════════════════════════════════════════════════════╗
        ║                      Demo Complete!                        ║
        ║                                                            ║
        ║  See README.md for detailed architecture explanation       ║
        ║  See /src/main/resources/strategies/ for real examples     ║
        ╚════════════════════════════════════════════════════════════╝
    """.trimIndent())
}

/**
 * Create mock context for demo
 */
fun createMockContext(stock: String, ltp: Double): Context {
    return Context(
        stock = stock,
        exchange = "NSE",
        ltp = ltp,
        ltpTime = LocalDateTime.now(),
        priceHistory = emptyList(),
        logger = object : Logger {
            override fun log(message: String) {
                // Silent logger for demo
            }
        }
    )
}
