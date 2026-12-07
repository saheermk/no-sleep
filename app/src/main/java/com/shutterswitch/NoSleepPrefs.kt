package com.shutterswitch

import android.content.Context

enum class KeepAwakeMode(val storageValue: String) {
    ONE_TIME("one_time"),
    ALWAYS("always");

    companion object {
        fun fromStorage(value: String?): KeepAwakeMode {
            return entries.firstOrNull { it.storageValue == value } ?: ALWAYS
        }
    }
}

object NoSleepPrefs {
    private const val PREFS_NAME = "no_sleep_prefs"
    private const val KEY_TIMEOUT_MINUTES = "timeout_minutes"
    private const val KEY_KEEP_AWAKE_MODE = "keep_awake_mode"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTimeoutMinutes(context: Context): Int =
        prefs(context).getInt(KEY_TIMEOUT_MINUTES, 0).coerceAtLeast(0)

    fun setTimeoutMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_TIMEOUT_MINUTES, minutes.coerceAtLeast(0)).apply()
    }

    fun getKeepAwakeMode(context: Context): KeepAwakeMode =
        KeepAwakeMode.fromStorage(prefs(context).getString(KEY_KEEP_AWAKE_MODE, null))

    fun setKeepAwakeMode(context: Context, mode: KeepAwakeMode) {
        prefs(context).edit().putString(KEY_KEEP_AWAKE_MODE, mode.storageValue).apply()
    }
}
