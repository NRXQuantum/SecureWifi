package com.practice.securewifi.check.model

import com.practice.securewifi.R

/**
 * Controls how long the app waits for a connection attempt to succeed before
 * moving on to the next password.
 *
 * The speed is expressed in passwords per minute: a higher value means a shorter
 * wait for each connection attempt. Presets are provided for convenience, and
 * users can also enter their own value.
 */
data class AttackSpeed(
    val perMinute: Int,
    val key: String,
    val labelRes: Int? = null
) {
    /** How long one connection attempt may take before it is considered failed. */
    val timeoutMs: Long = (60_000L / perMinute).coerceAtLeast(200L)

    /** How often the connection state is checked while waiting. */
    val pollIntervalMs: Long = (timeoutMs / 4).coerceIn(50L, 250L)

    val estimatedPerMinute: Int get() = perMinute

    val isCustom: Boolean get() = key == CUSTOM_KEY

    companion object {
        const val CUSTOM_KEY = "CUSTOM"
        const val MIN_PER_MINUTE = 1
        const val MAX_PER_MINUTE = 120

        val SLOW = AttackSpeed(10, "SLOW", R.string.attack_speed_slow)
        val NORMAL = AttackSpeed(20, "NORMAL", R.string.attack_speed_normal)
        val FAST = AttackSpeed(40, "FAST", R.string.attack_speed_fast)
        val MAXIMUM = AttackSpeed(60, "MAXIMUM", R.string.attack_speed_maximum)

        val presets = listOf(SLOW, NORMAL, FAST, MAXIMUM)

        val DEFAULT = NORMAL

        fun custom(perMinute: Int): AttackSpeed {
            return AttackSpeed(
                perMinute = perMinute.coerceIn(MIN_PER_MINUTE, MAX_PER_MINUTE),
                key = CUSTOM_KEY
            )
        }

        fun fromName(name: String?): AttackSpeed {
            return presets.firstOrNull { it.key == name } ?: DEFAULT
        }
    }
}
