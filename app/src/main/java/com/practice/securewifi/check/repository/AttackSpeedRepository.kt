package com.practice.securewifi.check.repository

import android.content.Context
import com.practice.securewifi.check.model.AttackSpeed

class AttackSpeedRepository(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun getAttackSpeed(): AttackSpeed {
        val customPerMinute = preferences.getInt(KEY_CUSTOM_PER_MINUTE, 0)
        if (customPerMinute in AttackSpeed.MIN_PER_MINUTE..AttackSpeed.MAX_PER_MINUTE) {
            return AttackSpeed.custom(customPerMinute)
        }
        return AttackSpeed.fromName(preferences.getString(KEY_ATTACK_SPEED, null))
    }

    fun setAttackSpeed(attackSpeed: AttackSpeed) {
        val editor = preferences.edit()
        if (attackSpeed.isCustom) {
            editor.putInt(KEY_CUSTOM_PER_MINUTE, attackSpeed.perMinute)
        } else {
            editor.putString(KEY_ATTACK_SPEED, attackSpeed.key)
            editor.remove(KEY_CUSTOM_PER_MINUTE)
        }
        editor.apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "securewifi_settings"
        const val KEY_ATTACK_SPEED = "attack_speed"
        const val KEY_CUSTOM_PER_MINUTE = "custom_attack_speed_per_minute"
    }
}
