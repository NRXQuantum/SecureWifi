package com.practice.securewifi.check.model

import com.practice.securewifi.R

/**
 * Controls how long the app waits for a connection attempt to succeed before
 * moving on to the next password. Slower speeds wait longer (more reliable for
 * slow networks), faster speeds test more passwords per minute.
 */
enum class AttackSpeed(
    val timeoutMs: Long,
    val pollIntervalMs: Long,
    val estimatedPerMinute: Int,
    val labelRes: Int
) {
    SLOW(6000L, 500L, 10, R.string.attack_speed_slow),
    NORMAL(3000L, 250L, 20, R.string.attack_speed_normal),
    FAST(1500L, 150L, 40, R.string.attack_speed_fast),
    MAXIMUM(1000L, 100L, 60, R.string.attack_speed_maximum);

    companion object {
        val DEFAULT = NORMAL

        fun fromName(name: String?): AttackSpeed {
            return values().firstOrNull { it.name == name } ?: DEFAULT
        }
    }
}
