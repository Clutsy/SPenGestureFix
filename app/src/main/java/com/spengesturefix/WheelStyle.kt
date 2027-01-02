package com.spengesturefix

import android.content.Context

/**
 * Visual style of the Air Command wheel.
 *
 * [MODERN] is the app's own even quarter-arc fan with labeled discs.
 * [RETRO] is the classic SpenCommand fan anchored in the lower-right corner:
 * either the original 18-frame animation extracted from SpenCommand itself,
 * or one of the embedded Air Command themes (see [WheelThemeCatalog]) drawn on
 * the authentic 196dp canvas. Classic is the default style.
 */
enum class WheelStyle(val labelResId: Int) {
    MODERN(R.string.wheel_style_modern),
    RETRO(R.string.wheel_style_retro);

    companion object {
        private const val PREFS = "spen_wheel"
        private const val KEY_STYLE = "wheel_style"

        /** Classic wheel is the default for a fresh install. */
        fun load(context: Context): WheelStyle =
            try {
                valueOf(
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getString(KEY_STYLE, RETRO.name) ?: RETRO.name
                )
            } catch (_: Exception) {
                RETRO
            }

        fun save(context: Context, style: WheelStyle) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_STYLE, style.name)
                .apply()
        }
    }

    /** Localized display name comes straight from [labelResId]. */
}
