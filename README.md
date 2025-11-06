# Trade Boxer Demo - Dynamic Algorithmic Trading System

This is a simplified demonstration project that outlines the key concepts and architecture of the Trade Boxer automatic trading system.

## Overview

Trade Boxer is a production-grade algorithmic trading platform that enables:

- **Hot-loadable Groovy Scripts**: Write trading strategies in Groovy, store in database, execute at runtime
- **Dynamic User Configuration**: Scripts define parameters, users configure them when creating plans
- **Flexible Execution**: Run strategies on intervals OR price triggers
- **State Persistence**: Multi-day strategies that maintain context between executions
- **Scale Automatically**: Apply one algo to entire stock indices (all constituents)
- **Built-in Guardrails**: Max investment limits, position controls, risk management

## Architecture Concepts

### 1. Scripts as Configuration

Traditional approach:
```
Strategy hardcoded → Modify code → Recompile → Redeploy → Test
```

Trade Boxer approach:
```
Write Groovy script → Save to DB → System loads at runtime → Execute
```

**Zero downtime. Zero redeployment.**

### 2. Dynamic Parameter Injection

Scripts define defaults, users override when creating plans:

```groovy
class MomentumStrategy extends BaseExecutableScript {
    // Defaults in script
    int lookbackPeriod = 14
    double buyThreshold = 0.6
    double sellThreshold = -0.3

    // User configures these per plan:
    // Plan 1: lookbackPeriod=20, buyThreshold=0.7
    // Plan 2: lookbackPeriod=10, buyThreshold=0.5
}
```

### 3. Execution Models

#### Interval-Based Execution
- Runs every N minutes during market hours (9:20 AM - 3:20 PM IST)
- Scheduler checks all active plans
- Executes script with current market data

#### Price-Triggered Execution
- WebSocket connection to Zerodha API
- Real-time LTP (Last Traded Price) cached in Redis
- Execute when price hits threshold

### 4. State Management

Scripts can maintain state across executions:

```groovy
class MultiDayStrategy extends BaseExecutableScript {
    @Transient // Not serialized
    BarSeries series

    // State that persists
    Double entryPrice
    LocalDateTime entryTime

    Decision execute(Context ctx) {
        if (entryPrice != null) {
            // We're in a position, check exit conditions
            if (ctx.ltp > entryPrice * 1.05) {
                entryPrice = null // Clear state
                return Decision.SELL
            }
        }
        // State automatically saved to DB
    }
}
```

### 5. Plan Structure

A **Plan** contains:
- Selected trading script
- Stock(s) to trade (or index → auto-creates plans for all constituents)
- User-configured parameters (override script defaults)
- Guardrails (max investment, position limits)
- Execution schedule (interval or price-trigger)

## Demo Components

### `/src/main/kotlin/demo/`

- **ScriptExecutor.kt**: Shows how Groovy scripts are loaded and executed at runtime
- **PlanManager.kt**: Demonstrates plan creation with user configurations
- **StateManager.kt**: Example of state serialization/deserialization
- **DecisionEngine.kt**: Routes execution and processes BUY/SELL/HOLD decisions

### `/src/main/resources/strategies/`

Sample Groovy trading strategies:

1. **MomentumStrategy.groovy**: Momentum-based trading using ROC indicator
2. **RSIStrategy.groovy**: RSI (Relative Strength Index) based entry/exit
3. **BreakoutStrategy.groovy**: Support/resistance breakout detection
4. **MultiDayHoldStrategy.groovy**: Demonstrates state persistence across days

## Key Technologies

- **Kotlin**: Core application logic
- **Groovy**: Dynamic scripting for trading strategies
- **GroovyClassLoader**: Runtime compilation and loading
- **TA4J**: Technical analysis indicators (RSI, ROC, SMA, EMA, etc.)
- **PostgreSQL + Ebean**: Database and ORM
- **Redis**: Real-time LTP caching
- **Zerodha Kite API**: Order execution and market data

## How It Works - Flow Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                     Trading Plan Creation                    │
│  User selects:                                              │
│  - Script: MomentumStrategy.groovy                          │
│  - Stocks: NIFTY50 index (50 constituents)                  │
│  - Config: lookbackPeriod=20, buyThreshold=0.7             │
│  - Guardrails: maxInvestment=50000, maxPositions=5         │
│  - Schedule: Every 5 minutes                                │
└─────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────┐
│                   System Auto-Creates                        │
│  50 individual plans (one per NIFTY50 stock)               │
│  Each with same config, separate state                      │
└─────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────┐
│                    Scheduler (Every Minute)                  │
│  Checks active plans during market hours                    │
│  Filters plans due for execution this minute                │
└─────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────┐
│                    For Each Plan:                            │
│  1. Load Groovy script from database                        │
│  2. Compile with GroovyClassLoader (cached)                 │
│  3. Inject user config (lookbackPeriod, buyThreshold)       │
│  4. Restore state from previous execution                   │
│  5. Fetch current LTP from Redis cache                      │
│  6. Build price history (BarSeries)                         │
└─────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────┐
│                    Execute Script                            │
│  script.execute(Context)                                    │
│  → Returns Decision: BUY / SELL / HOLD                      │
└─────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────┐
│                    Process Decision                          │
│  BUY  → Check guardrails → Place order via Zerodha API     │
│  SELL → Check positions → Exit order via Zerodha API       │
│  HOLD → No action                                           │
└─────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────┐
│                    Save State                                │
│  Serialize script state to database                         │
│  Next execution will restore this state                     │
└─────────────────────────────────────────────────────────────┘
```

## Example: Creating a Plan

```kotlin
// User creates plan via UI
val plan = Plan(
    scriptId = "momentum-strategy-v2",
    stocks = listOf("RELIANCE", "TCS", "INFY"),

    // User configures these (overrides script defaults)
    userConfig = mapOf(
        "lookbackPeriod" to 20,
        "buyThreshold" to 0.7,
        "sellThreshold" to -0.3,
        "riskPercent" to 2.0
    ),

    // Guardrails
    maxInvestmentPerStock = 50000.0,
    maxTotalInvestment = 150000.0,
    maxOpenPositions = 5,

    // Schedule
    executionInterval = 5, // minutes
    activeTime = TimeRange("09:20", "15:20")
)
```

## Example: Groovy Strategy

```groovy
import org.ta4j.core.*
import org.ta4j.core.indicators.*

class MomentumStrategy extends BaseExecutableScript {
    // User-configurable (defaults here)
    int lookbackPeriod = 14
    double buyThreshold = 0.6
    double sellThreshold = -0.3

    // Transient (not saved to DB)
    @Transient
    BarSeries series

    // State (persisted between executions)
    Double entryPrice
    Integer daysHeld

    @Override
    Decision execute(Context ctx) {
        // Build price series
        series = ctx.buildBarSeries(lookbackPeriod * 2)

        // Calculate momentum (Rate of Change)
        ROCIndicator roc = new ROCIndicator(
            new ClosePriceIndicator(series),
            lookbackPeriod
        )

        double momentum = roc.getValue(series.endIndex).doubleValue() / 100

        // Check if we're in a position
        if (entryPrice != null) {
            daysHeld++

            // Exit conditions
            if (momentum < sellThreshold) {
                return exitPosition("Momentum turned negative")
            }

            if (daysHeld > 20) {
                return exitPosition("Max holding period reached")
            }

            return Decision.HOLD
        }

        // Entry conditions
        if (momentum > buyThreshold) {
            entryPrice = ctx.ltp
            daysHeld = 0
            return Decision.BUY
        }

        return Decision.HOLD
    }

    private Decision exitPosition(String reason) {
        ctx.log("Exiting: $reason. Entry: $entryPrice, Exit: ${ctx.ltp}")
        entryPrice = null
        daysHeld = null
        return Decision.SELL
    }
}
```

## Running the Demo

This is a **conceptual demo** to illustrate architecture and design patterns. It shows:

1. How Groovy scripts are loaded and executed dynamically
2. How user configurations override script defaults
3. How state is managed across executions
4. How plans are structured and executed

To see the full production system, refer to the main `trade_boxer` project.

## Key Learnings from Production System

### 1. Runtime Compilation Works in Production
- GroovyClassLoader provides true hot-loading
- Script updates reflected immediately without restarts
- Caching compilation results for performance

### 2. State Management is Critical
- Serialize only necessary fields (use @Transient)
- JSON serialization for complex objects
- Restore state before each execution

### 3. Guardrails are Non-Negotiable
- Max investment per stock
- Max total investment
- Max open positions
- Max loss per trade (stop-loss)

### 4. Configuration > Code
- Let users configure rather than code
- Script defines what's configurable
- Users set values per plan

### 5. Dual Execution Modes Provide Flexibility
- Interval-based: Regular monitoring
- Price-triggered: React to market movements

## Production Features Not in Demo

- WebSocket real-time price updates
- Redis caching layer
- Zerodha API integration
- Vue.js frontend
- Order execution engine
- Position tracking
- P&L calculation
- Backtesting framework
- Strategy performance analytics

## License

This demo is for educational purposes to illustrate the architecture and design patterns used in the Trade Boxer system.

## Questions?

The full production system handles:
- Indian equity markets (NSE/BSE)
- Real-time order execution
- Portfolio management
- Risk management
- Multi-user support
- Encrypted credentials
- Comprehensive logging

Built with production-grade engineering practices.
