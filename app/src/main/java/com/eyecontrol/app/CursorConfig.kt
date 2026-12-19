package com.eyecontrol.app

import android.content.Context

object CursorConfig {
    private const val PREFS = "eye_cursor"
    private val palette = intArrayOf(0xFFDDF4FF.toInt(), 0xFF39D5FF.toInt(), 0xFFFFD54F.toInt(), 0xFF7CFF8A.toInt(), 0xFFFFFFFF.toInt())
    fun size(context: Context) = context.getSharedPreferences(PREFS, 0).getInt("size", 24).coerceIn(14, 52)
    fun color(context: Context) = palette[context.getSharedPreferences(PREFS, 0).getInt("color", 0).coerceIn(0, palette.lastIndex)]
    fun colorIndex(context: Context) = context.getSharedPreferences(PREFS, 0).getInt("color", 0).coerceIn(0, palette.lastIndex)
    fun saveSize(context: Context, value: Int) { context.getSharedPreferences(PREFS, 0).edit().putInt("size", value.coerceIn(14, 52)).apply() }
    fun nextColor(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, 0)
        val next = (prefs.getInt("color", 0) + 1) % palette.size
        prefs.edit().putInt("color", next).apply()
        return palette[next]
    }
}