package com.agupta07505.smartisland.data

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D8 cannot encode an invoke-direct/range with 256+ registers (the count wraps to 0 and the
 * class fails to verify at runtime: "invalid arg count (0) in invoke-direct/range").
 * The synthetic default constructor of SmartIslandSettings is the first to hit that limit:
 * this + params (long = 2 slots) + one int mask per 32 params + DefaultConstructorMarker.
 * If this test fails, split a group of settings into their own data class instead of adding fields.
 */
class SmartIslandSettingsLimitTest {
    @Test
    fun defaultConstructorStaysUnderDexRegisterLimit() {
        val ctor = SmartIslandSettings::class.java.declaredConstructors
            .maxByOrNull { it.parameterTypes.size }!!
        val slots = 1 + ctor.parameterTypes.sumOf { if (it == Long::class.javaPrimitiveType || it == Double::class.javaPrimitiveType) 2 else 1 as Int }
        assertTrue("SmartIslandSettings constructor uses $slots registers (limit 255, keep <= 252)", slots <= 252)
    }
}
