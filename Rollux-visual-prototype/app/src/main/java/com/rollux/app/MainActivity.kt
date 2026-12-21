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

// Rollux 0.2.0 candidate: multi-dice interface.
class MainActivity : Activity() {
    // Android's OS-backed secure entropy source; deliberately not seeded from the clock.
    private val rng = SecureRandom()
    private lateinit var dice: DiceView
    private lateinit var result: TextView
    private lateinit var breakdown: TextView
    private lateinit var rollButton: TextView
    private lateinit var countButtons: List<TextView>
    private var diceCount = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 12, 17)
        window.navigationBarColor = Color.rgb(10, 12, 17)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(20), dp(22), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(23, 26, 34), Color.rgb(8, 10, 15))
            )
        }

        root.addView(label("R O L L U X", 14f, 0xFFD8BD8D.toInt(), true),
            LinearLayout.LayoutParams(-1, dp(34)))
        root.addView(label("THE ART OF THE ROLL", 10f, 0xFF89909D.toInt()),
            LinearLayout.LayoutParams(-1, dp(24)))

        dice = DiceView(this)
        root.addView(dice, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(label("TOTAL", 10f, 0xFF89909D.toInt()),
            LinearLayout.LayoutParams(-1, dp(20)))
        result = label("—", 48f, 0xFFF2EBDD.toInt())
        root.addView(result, LinearLayout.LayoutParams(-1, dp(60)))
        breakdown = label("ROLL THE DICE", 11f, 0xFFB4A88F.toInt())
        root.addView(breakdown, LinearLayout.LayoutParams(-1, dp(26)))

        root.addView(label("NUMBER OF DICE", 10f, 0xFF89909D.toInt(), true),
            LinearLayout.LayoutParams(-1, dp(28)))
        val selector = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        countButtons = (1..5).map { number ->
            label(number.toString(), 14f, 0xFFF2EBDD.toInt(), true).apply {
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
        countButtons.forEach { selector.addView(it, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            marginStart = dp(4); marginEnd = dp(4)
        }) }
        root.addView(selector, LinearLayout.LayoutParams(-1, dp(48)))

        rollButton = label("ROLL DICE", 13f, 0xFF17191D.toInt(), true).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xFFD8BD8D.toInt())
            }
            setOnClickListener { roll() }
        }
        root.addView(rollButton, LinearLayout.LayoutParams(-1, dp(56)).apply {
            topMargin = dp(12)
        })
        root.addView(label("NO ADS  ·  NO TRACKING  ·  OFFLINE", 9f, 0xFF68717F.toInt()),
            LinearLayout.LayoutParams(-1, dp(30)))

        setContentView(root)
        dice.setDiceCount(diceCount)
        updateSelector()
    }

    private fun roll() {
        if (!rollButton.isEnabled) return
        val values = List(diceCount) { rng.nextInt(6) + 1 }
        rollButton.isEnabled = false
        rollButton.alpha = .58f
        result.text = "…"
        breakdown.text = "ROLLING"
        dice.roll(values) { finalValues ->
            result.text = finalValues.sum().toString()
            breakdown.text = finalValues.joinToString("   ·   ")
            rollButton.isEnabled = true
            rollButton.alpha = 1f
        }
    }

    private fun updateSelector() {
        countButtons.forEachIndexed { index, view ->
            view.background = selectorBackground(index + 1 == diceCount)
            view.setTextColor(if (index + 1 == diceCount) 0xFF17191D.toInt() else 0xFFE9E1D2.toInt())
        }
    }

    private fun selectorBackground(selected: Boolean) = GradientDrawable().apply {
        cornerRadius = dp(13).toFloat()
        if (selected) setColor(0xFFD8BD8D.toInt()) else {
            setColor(0xFF252A34.toInt())
            setStroke(dp(1), 0xFF3B414D.toInt())
        }
    }

    private fun label(textValue: String, size: Float, color: Int, medium: Boolean = false) =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            typeface = Typeface.create(
                if (medium) "sans-serif-medium" else "sans-serif-light",
                Typeface.NORMAL
            )
            letterSpacing = if (size < 16) .12f else 0f
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
