package com.myapk.assistant

import android.content.Context
import android.graphics.drawable.GradientDrawable

/** Shared, dependency-free native visual language for MyAssist screens. */
object MyAssistDesign {
    const val PAGE = 0xfff3f6fb.toInt()
    const val SURFACE = 0xffffffff.toInt()
    const val INK = 0xff19345a.toInt()
    const val MUTED = 0xff69798f.toInt()
    const val ACCENT = 0xff2867a8.toInt()
    const val BORDER = 0xffe1e8f1.toInt()

    fun cardBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 20).toFloat()
        setColor(SURFACE)
        setStroke(dp(context, 1), BORDER)
    }

    fun buttonBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 15).toFloat()
        setColor(0xffe8f0fa.toInt())
        setStroke(dp(context, 1), 0xffdce6f2.toInt())
    }

    fun fieldBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 13).toFloat()
        setColor(SURFACE)
        setStroke(dp(context, 1), BORDER)
    }

    fun navBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 18).toFloat()
        setColor(SURFACE)
        setStroke(dp(context, 1), BORDER)
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
