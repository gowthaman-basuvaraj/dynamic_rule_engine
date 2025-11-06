# Trade Boxer Architecture

## High-Level Architecture

```
┌──────────────────────────────────────────────────────────────────────┐
│                           USER INTERFACE                             │
│                          (Vue.js Frontend)                           │
│                                                                      │
│  ┌────────────┐  ┌────────────┐  ┌────────────┐  ┌────────────┐   │
│  │   Create   │  │   Select   │  │ Configure  │  │    Set     │   │
│  │   Script   │  │   Stocks   │  │ Parameters │  │ Guardrails │   │
│  └────────────┘  └────────────┘  └────────────┘  └────────────┘   │
└──────────────────────────────────────────────────────────────────────┘
                                   │
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                         PLAN MANAGEMENT LAYER                        │
│                                                                      │
│  ┌─────────────────────────────────────────────────────────────┐   │
│  │  Plan Creation                                              │   │
│  │  • Resolve stocks from index (NIFTY50 → 50 plans)          │   │
│  │  • Store user configuration                                │   │
│  │  • Initialize state                                        │   │
│  └─────────────────────────────────────────────────────────────┘   │
└──────────────────────────────────────────────────────────────────────┘
                                   │
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                        EXECUTION SCHEDULER                           │
│                                                                      │
│  Runs every minute during market hours (9:20 AM - 3:20 PM IST)      │
│                                                                      │
│  ┌─────────────────────────────────────────────────────────────┐   │
│  │  For each active plan:                                      │   │
│  │    1. Check if execution is due (interval or price trigger) │   │
│  │    2. Load script from database                             │   │
│  │    3. Send to Script Executor                               │   │
│  └─────────────────────────────────────────────────────────────┘   │
└──────────────────────────────────────────────────────────────────────┘
                                   │
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                        SCRIPT EXECUTION ENGINE                       │
│                                                                      │
│  ┌──────────────┐         ┌──────────────┐         ┌─────────────┐ │
│  │   Compile    │   →     │    Inject    │   →     │   Restore   │ │
│  │    Script    │         │   Config     │         │    State    │ │
│  │  (Groovy)    │         │   (User)     │         │    (DB)     │ │
│  └──────────────┘         └──────────────┘         └─────────────┘ │
│         │                         │                        │        │
│         └─────────────────────────┼────────────────────────┘        │
│                                   │                                 │
│                                   ▼                                 │
│                         ┌──────────────────┐                        │
│                         │  Execute Script  │                        │
│                         │  execute(ctx)    │                        │
│                         └──────────────────┘                        │
│                                   │                                 │
│                                   ▼                                 │
│                         ┌──────────────────┐                        │
│                         │  BUY/SELL/HOLD   │                        │
│                         │    Decision      │                        │
│                         └──────────────────┘                        │
│                                   │                                 │
│                                   ▼                                 │
│                         ┌──────────────────┐                        │
│                         │   Save State     │                        │
│                         │   to Database    │                        │
│                         └──────────────────┘                        │
└──────────────────────────────────────────────────────────────────────┘
                                   │
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                         DECISION PROCESSOR                           │
│                                                                      │
│  ┌──────────┐        ┌──────────┐        ┌──────────┐             │
│  │   BUY    │   →    │  Check   │   →    │  Place   │             │
│  │          │        │Guardrails│        │  Order   │             │
│  └──────────┘        └──────────┘        └──────────┘             │
│                                                │                     │
│  ┌──────────┐        ┌──────────┐        ┌──────────┐             │
│  │   SELL   │   →    │  Check   │   →    │  Exit    │             │
│  │          │        │ Position │        │  Order   │             │
│  └──────────┘        └──────────┘        └──────────┘             │
│                                                │                     │
│  ┌──────────┐                                                       │
│  │   HOLD   │   →    No Action                                     │
│  └──────────┘                                                       │
└──────────────────────────────────────────────────────────────────────┘
                                   │
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                         BROKER INTEGRATION                           │
│                         (Zerodha Kite API)                           │
│                                                                      │
│  • Place orders (Market/Limit)                                      │
│  • Track positions                                                  │
│  • Calculate P&L                                                    │
│  • WebSocket for real-time LTP                                      │
└──────────────────────────────────────────────────────────────────────┘
```

## Data Flow: Script Execution

```
┌─────────────────┐
│  PostgreSQL DB  │
│                 │
│  ┌───────────┐  │
│  │  Scripts  │  │────┐
│  └───────────┘  │    │
│                 │    │ 1. Load script source
│  ┌───────────┐  │    │
│  │   Plans   │  │────┤
│  └───────────┘  │    │ 2. Load user config
│                 │    │
│  ┌───────────┐  │    │
│  │   State   │  │────┤
│  └───────────┘  │    │ 3. Load previous state
└─────────────────┘    │
                       │
                       ▼
            ┌──────────────────┐
            │  ScriptExecutor  │
            │                  │
            │  • Compile       │
            │  • Inject config │
            │  • Restore state │
            └──────────────────┘
                       │
                       ▼
            ┌──────────────────┐
            │  Script Instance │
            │                  │
            │  lookbackPeriod: │ ← User config injected
            │    20            │   (was 14 in script)
            │                  │
            │  entryPrice:     │ ← State restored
            │    2450.0        │   (from previous run)
            └──────────────────┘
                       │
                       ▼
            ┌──────────────────┐
            │  execute(ctx)    │
            │                  │
            │  • Calculate     │
            │    indicators    │
            │  • Evaluate      │
            │    conditions    │
            │  • Update state  │
            └──────────────────┘
                       │
                       ▼
            ┌──────────────────┐
            │  Return Decision │
            │  + Updated State │
            └──────────────────┘
                       │
                       │ 4. Save new state
                       ▼
┌─────────────────┐
│  PostgreSQL DB  │
│                 │
│  ┌───────────┐  │
│  │   State   │◄─┤
│  │ (Updated) │  │
│  └───────────┘  │
└─────────────────┘
```

## State Management Lifecycle

```
┌────────────────────────────────────────────────────────────┐
│                     EXECUTION N                            │
│                                                            │
│  Load State:                                               │
│  {                                                         │
│    entryPrice: 2450.0,                                     │
│    daysHeld: 3,                                            │
│    executionCount: 12                                      │
│  }                                                         │
│                                                            │
│  Execute Script:                                           │
│  - Current LTP: 2580.0                                     │
│  - P&L: +5.3%                                              │
│  - Decision: SELL (profit target hit)                      │
│                                                            │
│  Save State:                                               │
│  {                                                         │
│    entryPrice: null,        ← Cleared (position exited)    │
│    daysHeld: null,                                         │
│    executionCount: 13       ← Incremented                  │
│  }                                                         │
└────────────────────────────────────────────────────────────┘
                           │
                           ▼
┌────────────────────────────────────────────────────────────┐
│                    EXECUTION N+1                           │
│                                                            │
│  Load State:                                               │
│  {                                                         │
│    entryPrice: null,        ← No position                  │
│    daysHeld: null,                                         │
│    executionCount: 13                                      │
│  }                                                         │
│                                                            │
│  Execute Script:                                           │
│  - Current LTP: 2400.0                                     │
│  - Momentum: +0.75 (strong)                                │
│  - Decision: BUY (entry signal)                            │
│                                                            │
│  Save State:                                               │
│  {                                                         │
│    entryPrice: 2400.0,      ← New position                 │
│    daysHeld: 0,                                            │
│    executionCount: 14                                      │
│  }                                                         │
└────────────────────────────────────────────────────────────┘
```

## Configuration Injection Flow

```
┌────────────────────────────────────────────────────┐
│  Groovy Script (in database)                      │
│                                                    │
│  class MomentumStrategy {                         │
│      int lookbackPeriod = 14      // Default      │
│      double buyThreshold = 0.6    // Default      │
│  }                                                 │
└────────────────────────────────────────────────────┘
                      │
                      │ Compile
                      ▼
┌────────────────────────────────────────────────────┐
│  Script Instance (in memory)                      │
│                                                    │
│  lookbackPeriod: 14                               │
│  buyThreshold: 0.6                                │
└────────────────────────────────────────────────────┘
                      │
                      │ Inject User Config
                      │ {"lookbackPeriod": 20, "buyThreshold": 0.7}
                      ▼
┌────────────────────────────────────────────────────┐
│  Script Instance (after injection)                │
│                                                    │
│  lookbackPeriod: 20           ← OVERRIDDEN        │
│  buyThreshold: 0.7            ← OVERRIDDEN        │
└────────────────────────────────────────────────────┘
                      │
                      │ Execute
                      ▼
            Uses configured values
```

## Multi-Plan Architecture

```
User creates plan:
  Script: MomentumStrategy
  Stocks: NIFTY50
  Config: {lookbackPeriod: 20, buyThreshold: 0.7}

                ↓

System creates 50 individual plans:

┌─────────────────┐  ┌─────────────────┐  ┌─────────────────┐
│  Plan #1        │  │  Plan #2        │  │  Plan #3        │
│  Stock: RELIANCE│  │  Stock: TCS     │  │  Stock: INFY    │
│  Config: {...}  │  │  Config: {...}  │  │  Config: {...}  │
│  State: {...}   │  │  State: {...}   │  │  State: {...}   │
└─────────────────┘  └─────────────────┘  └─────────────────┘

Each plan:
- Uses SAME script
- Uses SAME config
- Maintains SEPARATE state
- Executes INDEPENDENTLY
```

## Real-Time Price Updates

```
┌──────────────────┐
│  Zerodha WebSocket│
│  (NSE/BSE Ticks) │
└──────────────────┘
         │
         │ Price updates
         ▼
┌──────────────────┐
│  Redis Cache     │
│                  │
│  RELIANCE: 2450  │
│  TCS: 3720       │
│  INFY: 1580      │
│  ...             │
└──────────────────┘
         │
         │ Read LTP
         ▼
┌──────────────────┐
│  Script Context  │
│  ctx.ltp         │
└──────────────────┘
```

## Guardrails Enforcement

```
Script returns: BUY
         │
         ▼
    ┌─────────────────────────┐
    │  Check Guardrails       │
    │                         │
    │  ✓ Max investment?      │
    │  ✓ Max positions?       │
    │  ✓ Sufficient funds?    │
    │  ✓ Risk limits?         │
    └─────────────────────────┘
         │
         ├─ PASS ──→ Place Order
         │
         └─ FAIL ──→ Log warning, no order
```

## Dual Execution Modes

```
┌────────────────────────────────────┐
│          Plan Config               │
│  mode: TABLE or SCRIPT             │
└────────────────────────────────────┘
               │
               ▼
         ┌─────────┐
         │  Route  │
         └─────────┘
          /       \
         /         \
        ▼           ▼
┌──────────┐   ┌──────────┐
│  TABLE   │   │  SCRIPT  │
│  MODE    │   │  MODE    │
└──────────┘   └──────────┘
     │               │
     │               │
     ▼               ▼
Rule-driven    Algorithmic
(Simple)       (Complex)

Buy at X       Execute Groovy
Sell at Y      with indicators
Stop-loss Z    State management
```

## Technology Stack

```
┌─────────────────────────────────────────────────────┐
│                    Frontend                         │
│                    Vue.js 3                         │
└─────────────────────────────────────────────────────┘
                       │
                       │ REST API
                       ▼
┌─────────────────────────────────────────────────────┐
│                    Backend                          │
│                    Kotlin + Javalin                 │
│                                                     │
│  ┌─────────────┐  ┌─────────────┐  ┌────────────┐ │
│  │   Plan      │  │   Script    │  │  Execution │ │
│  │   Manager   │  │   Executor  │  │  Scheduler │ │
│  └─────────────┘  └─────────────┘  └────────────┘ │
└─────────────────────────────────────────────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────┐
│                  Data Layer                         │
│                                                     │
│  ┌──────────────┐         ┌──────────────┐        │
│  │  PostgreSQL  │         │    Redis     │        │
│  │  + Ebean ORM │         │   (Cache)    │        │
│  └──────────────┘         └──────────────┘        │
└─────────────────────────────────────────────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────┐
│              External Services                      │
│                                                     │
│  ┌──────────────┐         ┌──────────────┐        │
│  │   Zerodha    │         │    TA4J      │        │
│  │   Kite API   │         │  (Indicators)│        │
│  └──────────────┘         └──────────────┘        │
└─────────────────────────────────────────────────────┘
```

---

**The key insight**: Treating code (Groovy scripts) as configuration data enables zero-downtime strategy deployment and extreme flexibility.
