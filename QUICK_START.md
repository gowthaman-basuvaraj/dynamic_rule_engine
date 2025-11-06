# Trade Boxer Demo - Quick Start

## Project Structure

```
trade_boxer_demo/
├── README.md                           # Comprehensive architecture guide
├── QUICK_START.md                      # This file
├── build.gradle.kts                    # Gradle build configuration
│
├── src/main/kotlin/demo/               # Kotlin demonstration code
│   ├── BaseExecutableScript.kt         # Base class for all strategies
│   ├── ScriptExecutor.kt              # Groovy script loader & executor
│   ├── PlanManager.kt                 # Plan creation & management
│   └── DemoMain.kt                    # Runnable demo application
│
└── src/main/resources/strategies/      # Sample Groovy trading strategies
    ├── MomentumStrategy.groovy         # ROC-based momentum trading
    ├── RSIStrategy.groovy              # RSI mean-reversion strategy
    └── MultiDayHoldStrategy.groovy     # Multi-day with state tracking
```

## What Each File Does

### Kotlin Core (`src/main/kotlin/demo/`)

**BaseExecutableScript.kt**
- Abstract base class for all trading strategies
- Defines `execute()` method contract
- Provides Context object with market data
- Defines Decision enum (BUY/SELL/HOLD)

**ScriptExecutor.kt** ⭐ **Most Important**
- Shows how Groovy scripts are loaded at runtime
- Demonstrates dynamic compilation with GroovyClassLoader
- Injects user configuration into script instances
- Manages state save/restore between executions
- **This is the heart of "code as data" architecture**

**PlanManager.kt**
- Creates and manages trading plans
- Shows how index selection creates multiple plans
- Demonstrates user config override mechanism
- Handles guardrails and execution schedules

**DemoMain.kt**
- Runnable demo showing complete workflow
- Simulates multiple executions with state persistence
- Shows same script with different configurations

### Groovy Strategies (`src/main/resources/strategies/`)

**MomentumStrategy.groovy**
- Momentum-based strategy using ROC indicator
- User-configurable: lookbackPeriod, buyThreshold, sellThreshold
- State: entryPrice, daysHeld
- Good example for beginners

**RSIStrategy.groovy**
- RSI (Relative Strength Index) mean-reversion
- User-configurable: rsiPeriod, oversold/overbought thresholds
- Shows oversold buy, overbought sell logic

**MultiDayHoldStrategy.groovy** ⭐ **Most Advanced**
- Complex multi-day position management
- SMA crossover + RSI confirmation
- Tiered profit targets
- Trailing stop loss
- Execution history tracking
- **Best example of state management**

## Key Concepts Demonstrated

### 1. Hot-Loading Scripts
```kotlin
// Script source from database or file
val scriptSource = "class MyStrategy extends BaseExecutableScript { ... }"

// Compile at runtime
val scriptClass = groovyClassLoader.parseClass(scriptSource)

// Instantiate and execute
val instance = scriptClass.newInstance()
val decision = instance.execute(context)
```

### 2. User Configuration
```groovy
// Script defines defaults
class Strategy extends BaseExecutableScript {
    int lookbackPeriod = 14  // Default
    double buyThreshold = 0.6
}
```

```kotlin
// User overrides when creating plan
val userConfig = mapOf(
    "lookbackPeriod" to 20,  // Override to 20
    "buyThreshold" to 0.7    // Override to 0.7
)

// Injected via reflection before execution
```

### 3. State Persistence
```groovy
class Strategy extends BaseExecutableScript {
    @Transient  // Not saved
    BarSeries series

    // These ARE saved to database
    Double entryPrice
    Integer daysHeld

    Decision execute(Context ctx) {
        if (entryPrice != null) {
            // We're in position from previous execution
            daysHeld++
        }
        // State automatically saved after execution
    }
}
```

### 4. Plan Creation Flow
```
User creates plan
    ↓
Selects script: "MomentumStrategy"
    ↓
Chooses stocks: "NIFTY50" index
    ↓
System creates 50 plans (one per stock)
    ↓
Each plan has same config, separate state
```

## Running the Demo

```bash
# Build the project
./gradlew build

# Run the demo
./gradlew runDemo
```

## What You'll See

The demo will show:

1. **Single stock plan creation** - Create one plan for RELIANCE
2. **Index-based multi-plan** - Create 10 plans for BANKNIFTY constituents
3. **State persistence** - Execute same plan 3 times, showing state carry-over
4. **Configuration variants** - Same script, different configs (aggressive vs conservative)

## Learning Path

1. **Start with**: `DemoMain.kt` - See the complete flow
2. **Then read**: `ScriptExecutor.kt` - Understand hot-loading
3. **Then study**: `MomentumStrategy.groovy` - Simple strategy example
4. **Finally**: `MultiDayHoldStrategy.groovy` - Advanced state management

## Architecture Highlights

### Why This Works

**Traditional Approach:**
```
Strategy change → Modify code → Compile → Test → Deploy → Restart
```

**Trade Boxer Approach:**
```
Strategy change → Update script in DB → Next execution uses new version
```

**Zero downtime. Zero deployment.**

### The Secret Sauce

1. **Groovy's dynamic nature** - Scripts compile at runtime
2. **Reflection for config injection** - User values override script defaults
3. **State serialization** - Complex strategies span multiple days
4. **Database as code store** - Scripts are data, not deployments

## Real Production Features (Not in Demo)

- WebSocket real-time price feeds (Zerodha API)
- Redis caching for LTP (Last Traded Price)
- PostgreSQL + Ebean ORM
- Vue.js frontend
- Order execution engine
- Position tracking & P&L calculation
- Backtesting framework
- Multi-user support
- Encrypted credential storage

## Questions?

**Q: Can I modify a strategy while it's running?**
A: Yes! Update the script in DB. Next execution uses the new version.

**Q: How does state survive restarts?**
A: State is serialized to JSON and stored in PostgreSQL after each execution.

**Q: Can one script power multiple strategies?**
A: Yes! User configuration creates variants (aggressive vs conservative).

**Q: What about performance?**
A: GroovyClassLoader caches compiled classes. Compilation happens once.

**Q: Is this production-safe?**
A: Yes. The full Trade Boxer system runs this in production for real money.

## Next Steps

- Read `README.md` for complete architecture details
- Study the Groovy strategy files
- Explore `ScriptExecutor.kt` to see dynamic compilation
- Check the main `trade_boxer` project for production implementation

---

**Built for flexibility. Designed for speed. Zero-downtime strategy deployment.**
