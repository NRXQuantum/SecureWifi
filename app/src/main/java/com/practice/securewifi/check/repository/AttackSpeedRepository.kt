package com.practice.securewifi.check.repository

import android.content.Context
import com.practice.securewifi.check.model.AttackSpeed

class AttackSpeedRepository(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun getAttackSpeed(): AttackSpeed {
        return AttackSpeed.fromName(preferences.getString(KEY_ATTACK_SPEED, null))
    }

    fun setAttackSpeed(attackSpeed: AttackSpeed) {
        preferences.edit()
            .putString(KEY_ATTACK_SPEED, attackSpeed.name)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "securewifi_settings"
        const val KEY_ATTACK_SPEED = "attack_speed"
    }
}
