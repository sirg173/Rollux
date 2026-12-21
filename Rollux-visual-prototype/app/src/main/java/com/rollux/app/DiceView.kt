package com.rollux.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.*
import java.security.SecureRandom

/**
 * Native Canvas dice renderer.
 * Each die has an independent flight arc, lateral drift, tumble and damped landing.
 * No bitmap assets, network access or third-party graphics libraries.
 */
class DiceView(context: Context) : View(context) {
    private data class V(val x: Float, val y: Float, val z: Float)
    private data class Face(val vertices: List<V>, val normal: V, val pips: Int)
    private data class Die(
        var ax: Float = -0.42f, var ay: Float = 0.58f, var az: Float = -0.16f,
        var result: Int = 1,
        var travelX: Float = 0f, var elevation: Float = 0f,
        var phase: Float = 0f, var size: Float = 0f
    )

    private val random = SecureRandom()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val facePath = Path()
    private val ivory = Color.rgb(242, 235, 220)
    private val pipDark = Color.rgb(43, 40, 35)
    private val edge = Color.rgb(117, 106, 88)
    private var dice = mutableListOf(Die())
    private var activeAnimator: ValueAnimator? = null
    private var motionProgress = 0f

    private val faces = listOf(
        Face(listOf(V(-1f,-1f,1f),V(1f,-1f,1f),V(1f,1f,1f),V(-1f,1f,1f)),V(0f,0f,1f),1),
        Face(listOf(V(1f,-1f,-1f),V(-1f,-1f,-1f),V(-1f,1f,-1f),V(1f,1f,-1f)),V(0f,0f,-1f),6),
        Face(listOf(V(1f,-1f,1f),V(1f,-1f,-1f),V(1f,1f,-1f),V(1f,1f,1f)),V(1f,0f,0f),2),
        Face(listOf(V(-1f,-1f,-1f),V(-1f,-1f,1f),V(-1f,1f,1f),V(-1f,1f,-1f)),V(-1f,0f,0f),5),
        Face(listOf(V(-1f,-1f,-1f),V(1f,-1f,-1f),V(1f,-1f,1f),V(-1f,-1f,1f)),V(0f,-1f,0f),3),
        Face(listOf(V(-1f,1f,1f),V(1f,1f,1f),V(1f,1f,-1f),V(-1f,1f,-1f)),V(0f,1f,0f),4)
    )

    fun setDiceCount(count: Int) {
        activeAnimator?.cancel()
        activeAnimator = null
        motionProgress = 0f
        dice = MutableList(count.coerceIn(1, 5)) {
            Die(phase = random.nextFloat() * (2f * PI.toFloat()))
        }
        invalidate()
    }

    fun roll(results: List<Int>, onDone: (List<Int>) -> Unit) {
        if (activeAnimator?.isRunning == true) return
        val values = results.take(dice.size).map { it.coerceIn(1, 6) }
        if (values.size != dice.size) return

        val starts = dice.map { floatArrayOf(it.ax, it.ay, it.az) }
        val ends = values.map { finalAngles(it) }
        val turns = dice.map {
            floatArrayOf(
                (3 + random.nextInt(3)) * 2f * PI.toFloat(),
                (3 + random.nextInt(3)) * 2f * PI.toFloat(),
                (2 + random.nextInt(3)) * 2f * PI.toFloat()
            )
        }
        val duration = 2850L + random.nextInt(651)
        motionProgress = 0f

        activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                val t = animator.animatedValue as Float
                motionProgress = t
                dice.forEachIndexed { index, die ->
                    // A quick launch, several diminishing hops, then a soft settle.
                    val launch = sin((t * 2.65f + die.phase * .10f) * PI.toFloat()).absoluteValue
                    val bounceEnvelope = (1f - t).pow(1.18f)
                    val height = dp(34f + (index % 3) * 5f)
                    die.elevation = launch * bounceEnvelope * height
                    die.travelX = sin(t * PI.toFloat() * 1.65f + die.phase) *
                        dp(13f) * sin(PI.toFloat() * t) * (1f - .18f * t)

                    // Ease the spin while preserving whole revolutions at the landing pose.
                    val spin = 1f - (1f - t).pow(2.35f)
                    val settle = sin(t * PI.toFloat() * 9f + die.phase) *
                        (1f - t).pow(2.2f) * .075f
                    die.ax = starts[index][0] +
                        (ends[index][0] - starts[index][0] + turns[index][0]) * spin + settle
                    die.ay = starts[index][1] +
                        (ends[index][1] - starts[index][1] + turns[index][1]) * spin - settle * .7f
                    die.az = starts[index][2] +
                        (ends[index][2] - starts[index][2] + turns[index][2]) * spin + settle * .45f
                }
                invalidate()
                if (t >= 1f) {
                    dice.forEachIndexed { index, die ->
                        die.ax = ends[index][0]
                        die.ay = ends[index][1]
                        die.az = ends[index][2]
                        die.result = values[index]
                        die.travelX = 0f
                        die.elevation = 0f
                    }
                    motionProgress = 1f
                    activeAnimator = null
                    invalidate()
                    onDone(values)
                }
            }
            start()
        }
    }

    private fun finalAngles(value: Int): FloatArray = when (value) {
        1 -> floatArrayOf(0f, 0f, 0f)
        6 -> floatArrayOf(0f, PI.toFloat(), 0f)
        2 -> floatArrayOf(0f, -PI.toFloat() / 2f, 0f)
        5 -> floatArrayOf(0f, PI.toFloat() / 2f, 0f)
        3 -> floatArrayOf(-PI.toFloat() / 2f, 0f, 0f)
        else -> floatArrayOf(PI.toFloat() / 2f, 0f, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (dice.isEmpty() || width == 0 || height == 0) return
        val count = dice.size
        val columns = if (count <= 2) count else 2
        val rows = (count + columns - 1) / columns
        val cellW = width.toFloat() / columns
        val cellH = height.toFloat() / rows
        val unit = min(cellW * .34f, cellH * .34f).coerceAtLeast(dp(30f))
        val scale = unit * .88f

        dice.forEachIndexed { index, die ->
            val col = index % columns
            val row = index / columns
            val cx = cellW * (col + .5f)
            val cy = cellH * (row + .5f)
            die.size = scale
            drawGroundShadow(canvas, cx + die.travelX, cy, scale, die.elevation)
            drawDie(canvas, die, cx + die.travelX, cy - die.elevation, scale)
        }
    }

    private fun drawGroundShadow(c: Canvas, cx: Float, cy: Float, s: Float, elevation: Float) {
        val lift = (elevation / dp(42f)).coerceIn(0f, 1f)
        val shadowScale = 1f + lift * .42f
        val alpha = (92f - lift * 55f).toInt().coerceIn(18, 92)
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy + s * .55f, s * 1.2f * shadowScale,
            intArrayOf((alpha shl 24) or 0x006D6253, 0x1C6D6253, 0x00000000),
            floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP
        )
        c.drawOval(
            cx - s * .92f * shadowScale, cy + s * .62f,
            cx + s * .92f * shadowScale, cy + s * .98f + lift * s * .12f, paint
        )
        paint.shader = null
    }

    private fun drawDie(c: Canvas, die: Die, cx: Float, cy: Float, s: Float) {
        val visible = faces.map { face ->
            val normal = rotate(face.normal, die)
            Triple(face, face.vertices.map { project(rotate(it, die), cx, cy, s) }, normal)
        }.sortedBy { it.third.z }

        // A fixed studio light gives every face a consistent, physical-looking response.
        val lightX = -.42f
        val lightY = -.58f
        val lightZ = .70f
        visible.forEach { (face, points, normal) ->
            if (normal.z < -.08f) return@forEach
            roundedQuad(facePath, points, s * .105f)
            val illumination = (normal.x * lightX + normal.y * lightY + normal.z * lightZ)
                .coerceIn(-.65f, 1f)
            val shade = (.68f + illumination * .22f).coerceIn(.48f, .94f)
            val base = mix(Color.rgb(226, 218, 201), ivory, shade)
            val highlight = mix(base, Color.rgb(255, 251, 239), .22f)
            val lower = mix(base, Color.rgb(151, 137, 113), .24f)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                points.minOf { it.x } - s * .25f, points.minOf { it.y } - s * .30f,
                points.maxOf { it.x } + s * .25f, points.maxOf { it.y } + s * .30f,
                highlight, lower, Shader.TileMode.CLAMP
            )
            c.drawPath(facePath, paint)
            paint.shader = null

            // Fully opaque edge bevels: no translucent face overlays or glass-like sheen.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.65f)
            paint.color = Color.rgb(111, 99, 79)
            c.drawPath(facePath, paint)
            paint.strokeWidth = dp(.75f)
            paint.color = Color.rgb(250, 244, 229)
            c.drawPath(facePath, paint)
            paint.style = Paint.Style.FILL
            drawPips(c, points, face.pips, s)
        }
    }

    private fun roundedQuad(path: Path, q: List<PointF>, radius: Float) {
        val starts = q.indices.map { i ->
            val prev = q[(i + 3) % 4]; val cur = q[i]
            val dx = prev.x - cur.x; val dy = prev.y - cur.y
            val length = hypot(dx, dy).coerceAtLeast(1f)
            PointF(cur.x + dx / length * radius, cur.y + dy / length * radius)
        }
        val ends = q.indices.map { i ->
            val next = q[(i + 1) % 4]; val cur = q[i]
            val dx = next.x - cur.x; val dy = next.y - cur.y
            val length = hypot(dx, dy).coerceAtLeast(1f)
            PointF(cur.x + dx / length * radius, cur.y + dy / length * radius)
        }
        path.reset()
        path.moveTo((ends[0].x + starts[1].x) * .5f, (ends[0].y + starts[1].y) * .5f)
        for (i in 1..4) {
            val k = i % 4
            path.quadTo(q[k].x, q[k].y,
                (ends[k].x + starts[(k + 1) % 4].x) * .5f,
                (ends[k].y + starts[(k + 1) % 4].y) * .5f)
        }
        path.close()
    }

    private fun drawPips(c: Canvas, q: List<PointF>, number: Int, size: Float) {
        val coords = when (number) {
            1 -> listOf(.5f to .5f)
            2 -> listOf(.28f to .28f, .72f to .72f)
            3 -> listOf(.28f to .28f, .5f to .5f, .72f to .72f)
            4 -> listOf(.28f to .28f, .72f to .28f, .28f to .72f, .72f to .72f)
            5 -> listOf(.28f to .28f, .72f to .28f, .5f to .5f, .28f to .72f, .72f to .72f)
            else -> listOf(.28f to .23f, .72f to .23f, .28f to .5f, .72f to .5f, .28f to .77f, .72f to .77f)
        }
        fun point(u: Float, v: Float): PointF {
            val x1 = q[0].x + (q[1].x - q[0].x) * u
            val y1 = q[0].y + (q[1].y - q[0].y) * u
            val x2 = q[3].x + (q[2].x - q[3].x) * u
            val y2 = q[3].y + (q[2].y - q[3].y) * u
            return PointF(x1 + (x2 - x1) * v, y1 + (y2 - y1) * v)
        }
        val radius = size * .092f
        coords.forEach { (u, v) ->
            val pt = point(u, v)

            // Recessed, ink-filled pip: a solid bevel, a dark inset and a restrained
            // upper-left rim highlight. Every die surface pixel is fully opaque.
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(118, 105, 84)
            c.drawCircle(pt.x, pt.y, radius * 1.13f, paint)

            paint.color = Color.rgb(38, 34, 28)
            c.drawCircle(pt.x + radius * .08f, pt.y + radius * .10f, radius * .99f, paint)

            paint.shader = RadialGradient(
                pt.x - radius * .24f, pt.y - radius * .28f, radius * 1.18f,
                intArrayOf(
                    Color.rgb(20, 19, 17),
                    Color.rgb(29, 27, 23),
                    Color.rgb(49, 44, 36)
                ),
                floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP
            )
            c.drawCircle(pt.x + radius * .05f, pt.y + radius * .07f, radius * .86f, paint)
            paint.shader = null

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(dp(.55f), radius * .075f)
            paint.color = Color.rgb(174, 160, 136)
            c.drawArc(
                pt.x - radius * .91f, pt.y - radius * .91f,
                pt.x + radius * .91f, pt.y + radius * .91f,
                205f, 82f, false, paint
            )
            paint.style = Paint.Style.FILL
        }
        paint.shader = null
    }

    private fun rotate(v: V, die: Die): V {
        val cx = cos(die.ax); val sx = sin(die.ax)
        val cy = cos(die.ay); val sy = sin(die.ay)
        val cz = cos(die.az); val sz = sin(die.az)
        val y = v.y * cx - v.z * sx
        val z = v.y * sx + v.z * cx
        val x2 = v.x * cy + z * sy
        val z2 = -v.x * sy + z * cy
        return V(x2 * cz - y * sz, x2 * sz + y * cz, z2)
    }

    private fun project(v: V, cx: Float, cy: Float, s: Float): PointF {
        val factor = 5.2f / (5.2f - v.z)
        return PointF(cx + v.x * s * factor, cy + v.y * s * factor)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        )
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
}
