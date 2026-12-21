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

// Rollux 0.3.0: opaque, edge-to-edge-safe visual refresh.
class MainActivity : Activity() {
    private val rng = SecureRandom()
    private lateinit var dice: DiceView
    private lateinit var result: TextView
    private lateinit var breakdown: TextView
    private lateinit var rollButton: TextView
    private lateinit var countButtons: List<TextView>
    private var diceCount = 1

    private val backgroundColor = Color.rgb(15, 17, 21)
    private val panelColor = Color.rgb(25, 28, 34)
    private val gold = Color.rgb(220, 190, 137)
    private val ivory = Color.rgb(244, 239, 228)
    private val muted = Color.rgb(145, 149, 158)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        window.decorView.systemUiVisibility = 0
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(18), dp(22), dp(14))
            setBackgroundColor(backgroundColor)
        }
        // Android 15 enforces edge-to-edge for target SDK 35. Keep the app
        // opaque and inset the content so it never sits beneath system bars.
        root.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(dp(22), dp(18) + insets.systemWindowInsetTop,
                dp(22), dp(14) + insets.systemWindowInsetBottom)
            insets
        }

        val brand = label("ROLLUX", 17f, gold, true).apply { letterSpacing = .24f }
        root.addView(brand, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(label("THE ART OF THE ROLL", 10f, muted, true),
            LinearLayout.LayoutParams(-1, dp(22)))

        dice = DiceView(this).apply {
            background = panel(panelColor, dp(24).toFloat(), 0xFF343943.toInt(), dp(1))
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        root.addView(dice, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(18)
            bottomMargin = dp(18)
        })

        val resultPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = panel(panelColor, dp(22).toFloat(), 0xFF343943.toInt(), dp(1))
            setPadding(dp(12), dp(12), dp(12), dp(10))
        }
        resultPanel.addView(label("TOTAL", 10f, muted, true),
            LinearLayout.LayoutParams(-1, dp(20)))
        result = label("—", 48f, ivory, true)
        resultPanel.addView(result, LinearLayout.LayoutParams(-1, dp(58)))
        breakdown = label("READY TO ROLL", 11f, gold)
        resultPanel.addView(breakdown, LinearLayout.LayoutParams(-1, dp(24)))
        root.addView(resultPanel, LinearLayout.LayoutParams(-1, dp(126)))

        root.addView(label("NUMBER OF DICE", 10f, muted, true),
            LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(12) })
        val selector = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        countButtons = (1..5).map { number ->
            label(number.toString(), 14f, ivory, true).apply {
                background = selectorBackground(number == diceCount)
                setOnClickListener {
                    if (rollButton.isEnabled) {
                        diceCount = number
                        dice.setDiceCount(number)
                        updateSelector()
                        result.text = "—"
                        breakdown.text = "READY TO ROLL"
                    }
                }
            }
        }
        countButtons.forEach { selector.addView(it, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginStart = dp(4); marginEnd = dp(4)
        }) }
        root.addView(selector, LinearLayout.LayoutParams(-1, dp(50)))

        rollButton = label("ROLL DICE", 13f, Color.rgb(22, 23, 26), true).apply {
            letterSpacing = .12f
            background = panel(gold, dp(17).toFloat())
            setOnClickListener { roll() }
        }
        root.addView(rollButton, LinearLayout.LayoutParams(-1, dp(56)).apply {
            topMargin = dp(12)
        })
        root.addView(label("NO ADS   ·   NO TRACKING   ·   OFFLINE", 9f, muted),
            LinearLayout.LayoutParams(-1, dp(30)))

        setContentView(root)
        dice.setDiceCount(diceCount)
        updateSelector()
    }

    private fun roll() {
        if (!rollButton.isEnabled) return
        val values = List(diceCount) { rng.nextInt(6) + 1 }
        rollButton.isEnabled = false
        rollButton.alpha = .62f
        result.text = "…"
        breakdown.text = "ROLLING"
        dice.roll(values) { finalValues ->
            result.text = finalValues.sum().toString()
            breakdown.text = finalValues.joinToString("     ·     ")
            rollButton.isEnabled = true
            rollButton.alpha = 1f
        }
    }

    private fun updateSelector() {
        countButtons.forEachIndexed { index, view ->
            val selected = index + 1 == diceCount
            view.background = selectorBackground(selected)
            view.setTextColor(if (selected) Color.rgb(22, 23, 26) else ivory)
        }
    }

    private fun selectorBackground(selected: Boolean) =
        if (selected) panel(gold, dp(14).toFloat())
        else panel(Color.rgb(34, 38, 46), dp(14).toFloat(), 0xFF454B57.toInt(), dp(1))

    private fun panel(color: Int, radius: Float, stroke: Int? = null, strokeWidth: Int = 0) =
        GradientDrawable().apply {
            cornerRadius = radius
            setColor(color)
            if (stroke != null) setStroke(strokeWidth, stroke)
        }

    private fun label(textValue: String, size: Float, color: Int, medium: Boolean = false) =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            typeface = Typeface.create(
                if (medium) "sans-serif-medium" else "sans-serif",
                Typeface.NORMAL
            )
            letterSpacing = if (size < 16) .08f else 0f
            includeFontPadding = false
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
