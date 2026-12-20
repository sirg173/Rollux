package com.rollux.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.security.SecureRandom

class MainActivity : Activity() {
    private val rng = SecureRandom()
    private lateinit var die: DiceView
    private lateinit var value: TextView
    private lateinit var button: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11,13,18)
        window.navigationBarColor = Color.rgb(11,13,18)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(28), dp(24), dp(22))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(20,23,31), Color.rgb(9,11,16)))
        }
        root.addView(text("R O L L U X", 14f, 0xFFD0B382.toInt(), true), LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(text("THE ART OF THE ROLL", 10f, 0xFF858B99.toInt()), LinearLayout.LayoutParams(-1, dp(26)))
        die = DiceView(this)
        root.addView(die, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(text("RESULT", 10f, 0xFF858B99.toInt()), LinearLayout.LayoutParams(-1, dp(22)))
        value = text("—", 48f, 0xFFF0E8D8.toInt())
        root.addView(value, LinearLayout.LayoutParams(-1, dp(64)))
        root.addView(text("D6  ·  SIX-SIDED DIE", 11f, 0xFF858B99.toInt()), LinearLayout.LayoutParams(-1, dp(30)))
        button = text("ROLL DICE", 13f, 0xFF17191D.toInt(), true).apply {
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xFFD0B382.toInt()) }
            setOnClickListener {
                isEnabled = false; alpha = .6f; value.text = "…"
                die.roll(rng.nextInt(6) + 1) { n -> value.text = n.toString(); button.isEnabled = true; button.alpha = 1f }
            }
        }
        root.addView(button, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(18) })
        root.addView(text("NO ADS  ·  NO TRACKING  ·  OFFLINE", 9f, 0xFF656C7A.toInt()), LinearLayout.LayoutParams(-1, dp(38)))
        setContentView(root)
    }

    private fun text(s: String, size: Float, color: Int, medium: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif-light", Typeface.NORMAL)
        letterSpacing = if (size < 16) .12f else 0f
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
