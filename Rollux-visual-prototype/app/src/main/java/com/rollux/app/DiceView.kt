package com.rollux.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.*
import java.security.SecureRandom

/** Canvas-only ivory D6 renderer. No bitmap assets or third-party libraries. */
class DiceView(context: Context) : View(context) {
    private data class V(val x: Float, val y: Float, val z: Float)
    private data class Face(val vertices: List<V>, val normal: V, val pips: Int)
    private data class Die(
        var ax: Float = -0.42f, var ay: Float = 0.58f, var az: Float = -0.16f,
        var result: Int = 1, var offsetX: Float = 0f, var offsetY: Float = 0f,
        var size: Float = 0f
    )

    private val random = SecureRandom()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val facePath = Path()
    private val ivory = Color.rgb(239, 232, 216)
    private val pip = Color.rgb(49, 47, 43)
    private var dice = mutableListOf(Die())
    private var activeAnimator: ValueAnimator? = null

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
        dice = MutableList(count.coerceIn(1, 5)) { Die() }
        requestLayout()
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
        val duration = 2700L + random.nextInt(701)
        activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator(1.0f)
            addUpdateListener { animator ->
                val t = animator.animatedValue as Float
                val eased = 1f - (1f - t).pow(3f)
                dice.forEachIndexed { index, die ->
                    val wobble = sin(t * PI * 7.0).toFloat() * (1f - t) * 0.10f
                    die.ax = starts[index][0] + (ends[index][0] + turns[index][0] - starts[index][0]) * eased + wobble
                    die.ay = starts[index][1] + (ends[index][1] + turns[index][1] - starts[index][1]) * eased - wobble * .7f
                    die.az = starts[index][2] + (ends[index][2] + turns[index][2] - starts[index][2]) * eased
                }
                invalidate()
                if (t >= 1f) {
                    dice.forEachIndexed { index, die ->
                        die.ax = ends[index][0]; die.ay = ends[index][1]; die.az = ends[index][2]
                        die.result = values[index]
                    }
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
            die.offsetX = cx
            die.offsetY = cy
            die.size = scale
            drawDie(canvas, die, cx, cy, scale)
        }
    }

    private fun drawDie(c: Canvas, die: Die, cx: Float, cy: Float, s: Float) {
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx, cy + s * .55f, s * 1.35f,
            intArrayOf(0x447F7567, 0x167F7567, 0x00000000),
            floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawOval(cx - s * 1.05f, cy + s * .66f, cx + s * 1.05f, cy + s * 1.02f, paint)
        paint.shader = null

        val visible = faces.map { face ->
            val rotatedNormal = rotate(face.normal, die)
            Triple(face, face.vertices.map { project(rotate(it, die), cx, cy, s) }, rotatedNormal.z)
        }.sortedBy { it.third }

        visible.forEach { (face, points, depth) ->
            if (depth < -.08f) return@forEach
            roundedQuad(facePath, points, s * .095f)
            val light = (.72f + depth * .18f).coerceIn(.48f, .96f)
            val base = mix(ivory, Color.rgb(158, 148, 131), 1f - light)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                points.minOf { it.x }, points.minOf { it.y },
                points.maxOf { it.x }, points.maxOf { it.y },
                mix(base, Color.WHITE, .24f), mix(base, Color.rgb(139, 128, 111), .22f),
                Shader.TileMode.CLAMP
            )
            c.drawPath(facePath, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.2f)
            paint.color = 0x88766D60.toInt()
            c.drawPath(facePath, paint)
            paint.style = Paint.Style.FILL
            drawPips(c, points, face.pips, s)
        }
    }

    private fun roundedQuad(path: Path, q: List<PointF>, radius: Float) {
        fun mid(a: PointF, b: PointF) = PointF((a.x + b.x) * .5f, (a.y + b.y) * .5f)
        path.reset()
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
        val radius = size * .095f
        coords.forEach { (u, v) ->
            val pt = point(u, v)
            // Soft offset shadow gives each pip a recessed, engraved appearance.
            paint.shader = RadialGradient(pt.x - radius * .22f, pt.y - radius * .28f, radius * 1.55f,
                intArrayOf(0xFF25231F.toInt(), 0xFF37332D.toInt(), 0xFF655D51.toInt()),
                floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(pt.x + radius * .08f, pt.y + radius * .10f, radius * 1.13f, paint)
            paint.shader = null
            paint.color = 0x99FFFFFF.toInt()
            c.drawCircle(pt.x - radius * .20f, pt.y - radius * .22f, radius * .94f, paint)
            paint.shader = RadialGradient(pt.x - radius * .25f, pt.y - radius * .30f, radius * 1.2f,
                intArrayOf(0xFF25231F.toInt(), 0xFF39352F.toInt(), 0xFF4A443A.toInt()),
                floatArrayOf(0f, .68f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(pt.x, pt.y, radius * .82f, paint)
            paint.shader = null
        }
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
