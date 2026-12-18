package com.myapk.assistant

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable

/** Shared Samsung-inspired visual language. Uses platform widgets and no network assets. */
object MyAssistDesign {
    const val PAGE = 0xfff5f6fa.toInt()
    const val SURFACE = 0xffffffff.toInt()
    const val INK = 0xff111827.toInt()
    const val MUTED = 0xff6b7280.toInt()
    const val ACCENT = 0xff2563a6.toInt()
    const val ACCENT_SOFT = 0xffeaf2fc.toInt()
    const val BORDER = 0xffe7eaf0.toInt()
    const val SUCCESS = 0xff19765b.toInt()

    fun cardBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 24).toFloat()
        setColor(SURFACE)
        setStroke(dp(context, 1), BORDER)
    }

    fun heroBackground(context: Context) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xffe7f0ff.toInt(), 0xfff3f6ff.toInt())
    ).apply {
        cornerRadius = dp(context, 28).toFloat()
        setStroke(dp(context, 1), 0xffdce7f7.toInt())
    }

    fun buttonBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 18).toFloat()
        setColor(ACCENT_SOFT)
        setStroke(dp(context, 1), 0xffe0e9f6.toInt())
    }

    fun primaryButtonBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 18).toFloat()
        setColor(ACCENT)
    }

    fun fieldBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 17).toFloat()
        setColor(SURFACE)
        setStroke(dp(context, 1), BORDER)
    }

    fun navBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 24).toFloat()
        setColor(SURFACE)
        setStroke(dp(context, 1), BORDER)
    }

    fun selectedNavBackground(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 18).toFloat()
        setColor(ACCENT_SOFT)
    }

    fun ripple(context: Context, content: android.graphics.drawable.Drawable): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(0x223b82c4), content, null)

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
