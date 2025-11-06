package demo

import groovy.lang.GroovyClassLoader
import groovy.lang.GroovyObject
import java.io.File
import java.lang.reflect.Field

/**
 * Demonstrates how Groovy trading scripts are loaded and executed at runtime.
 *
 * Key concepts:
 * 1. Scripts stored as text (in DB or files)
 * 2. Dynamically compiled using GroovyClassLoader
 * 3. User configurations injected via reflection
 * 4. State restored before execution
 * 5. State saved after execution
 *
 * This is the heart of the "code as data" architecture.
 */
class ScriptExecutor {

    private val groovyClassLoader = GroovyClassLoader(this::class.java.classLoader)
    private val compiledScriptCache = mutableMapOf<String, Class<*>>()

    /**
     * Execute a trading script with user configuration and state.
     *
     * @param scriptSource Groovy source code (from database or file)
     * @param scriptId Unique identifier for caching
     * @param userConfig User-provided parameter overrides
     * @param savedState State from previous execution (JSON)
     * @param context Market data and utilities
     * @return ExecutionResult with decision and new state
     */
    fun executeScript(
        scriptSource: String,
        scriptId: String,
        userConfig: Map<String, Any>,
        savedState: Map<String, Any>?,
        context: Context
    ): ExecutionResult {
        println("=== Executing Script: $scriptId ===")

        // Step 1: Compile (or get from cache)
        val scriptClass = compileScript(scriptSource, scriptId)

        // Step 2: Instantiate
        val scriptInstance = scriptClass.getDeclaredConstructor().newInstance() as BaseExecutableScript

        // Step 3: Inject user configuration
        injectUserConfig(scriptInstance, userConfig)

        // Step 4: Restore state
        if (savedState != null) {
            restoreState(scriptInstance, savedState)
        }

        // Step 5: Execute
        println("Executing strategy...")
        val decision = scriptInstance.execute(context)

        // Step 6: Capture new state
        val newState = captureState(scriptInstance)

        println("Decision: $decision")
        println("=== Execution Complete ===\n")

        return ExecutionResult(
            decision = decision,
            newState = newState,
            scriptInstance = scriptInstance
        )
    }

    /**
     * Compile Groovy script to Class.
     * Uses cache to avoid recompilation if script hasn't changed.
     */
    private fun compileScript(scriptSource: String, scriptId: String): Class<*> {
        // In production, check if script changed before recompiling
        if (compiledScriptCache.containsKey(scriptId)) {
            println("Using cached compilation for $scriptId")
            return compiledScriptCache[scriptId]!!
        }

        println("Compiling script $scriptId...")
        val scriptClass = groovyClassLoader.parseClass(scriptSource, scriptId)
        compiledScriptCache[scriptId] = scriptClass
        println("Compilation successful")

        return scriptClass
    }

    /**
     * Inject user configuration into script instance.
     *
     * User config overrides default values defined in the script.
     *
     * Example:
     * Script defines: int lookbackPeriod = 14
     * User config: {"lookbackPeriod": 20}
     * Result: lookbackPeriod becomes 20
     */
    private fun injectUserConfig(scriptInstance: BaseExecutableScript, userConfig: Map<String, Any>) {
        if (userConfig.isEmpty()) {
            println("No user config to inject")
            return
        }

        println("Injecting user config: $userConfig")

        userConfig.forEach { (fieldName, value) ->
            try {
                val field = findField(scriptInstance::class.java, fieldName)
                field?.let {
                    it.isAccessible = true
                    it.set(scriptInstance, convertValue(value, it.type))
                    println("  ✓ Set $fieldName = $value")
                }
            } catch (e: Exception) {
                println("  ✗ Failed to set $fieldName: ${e.message}")
            }
        }
    }

    /**
     * Restore state from previous execution.
     *
     * State includes fields like:
     * - entryPrice
     * - entryTime
     * - daysHeld
     * - etc.
     *
     * Fields marked with @Transient are NOT restored.
     */
    private fun restoreState(scriptInstance: BaseExecutableScript, savedState: Map<String, Any>) {
        println("Restoring state: $savedState")

        savedState.forEach { (fieldName, value) ->
            try {
                val field = findField(scriptInstance::class.java, fieldName)
                field?.let {
                    // Skip transient fields
                    if (it.isAnnotationPresent(Transient::class.java)) {
                        return@forEach
                    }

                    it.isAccessible = true
                    it.set(scriptInstance, convertValue(value, it.type))
                    println("  ✓ Restored $fieldName = $value")
                }
            } catch (e: Exception) {
                println("  ✗ Failed to restore $fieldName: ${e.message}")
            }
        }
    }

    /**
     * Capture current state after execution.
     *
     * This state will be saved to database and restored on next execution.
     */
    private fun captureState(scriptInstance: BaseExecutableScript): Map<String, Any?> {
        val state = mutableMapOf<String, Any?>()

        // Get all fields from the instance
        getAllFields(scriptInstance::class.java).forEach { field ->
            try {
                // set only config fields
                if (field.isAnnotationPresent(Config::class.java)) {

                    field.isAccessible = true
                    val value = field.get(scriptInstance)

                    // Only save non-null values
                    if (value != null) {
                        state[field.name] = value
                    }
                }
            } catch (e: Exception) {
                // Ignore fields we can't access
            }
        }

        println("Captured state: ${state.keys}")
        return state
    }

    /**
     * Find field in class hierarchy
     */
    private fun findField(clazz: Class<*>, fieldName: String): Field? {
        var currentClass: Class<*>? = clazz
        while (currentClass != null) {
            try {
                return currentClass.getDeclaredField(fieldName)
            } catch (e: NoSuchFieldException) {
                currentClass = currentClass.superclass
            }
        }
        return null
    }

    /**
     * Get all fields from class and superclasses
     */
    private fun getAllFields(clazz: Class<*>): List<Field> {
        val fields = mutableListOf<Field>()
        var currentClass: Class<*>? = clazz

        while (currentClass != null && currentClass != Object::class.java) {
            fields.addAll(currentClass.declaredFields)
            currentClass = currentClass.superclass
        }

        return fields
    }

    /**
     * Convert value to target type.
     * Handles common conversions (Int, Double, String, Boolean, etc.)
     */
    private fun convertValue(value: Any, targetType: Class<*>): Any {
        return when {
            targetType.isAssignableFrom(value::class.java) -> value
            targetType == Int::class.java || targetType == Integer::class.java -> {
                when (value) {
                    is Number -> value.toInt()
                    is String -> value.toInt()
                    else -> value
                }
            }
            targetType == Double::class.java || targetType == java.lang.Double::class.java -> {
                when (value) {
                    is Number -> value.toDouble()
                    is String -> value.toDouble()
                    else -> value
                }
            }
            targetType == Boolean::class.java || targetType == java.lang.Boolean::class.java -> {
                when (value) {
                    is Boolean -> value
                    is String -> value.toBoolean()
                    else -> value
                }
            }
            else -> value
        }
    }

    /**
     * Clear the compiled script cache (useful for development)
     */
    fun clearCache() {
        compiledScriptCache.clear()
        println("Script cache cleared")
    }
}

/**
 * Result of script execution
 */
data class ExecutionResult(
    val decision: Decision,
    val newState: Map<String, Any?>,
    val scriptInstance: BaseExecutableScript
)
