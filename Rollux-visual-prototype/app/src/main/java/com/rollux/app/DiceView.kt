package com.rollux.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.*

/** Procedural, lightweight perspective D6 renderer. Uses Android Canvas only. */
class DiceView(context: Context) : View(context) {
    private var ax = -.48f
    private var ay = .62f
    private var az = -.12f
    private var busy = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val ivory = Color.rgb(239,232,216)
    private val dark = Color.rgb(42,44,48)
    private data class V(val x: Float, val y: Float, val z: Float)
    private data class F(val v: List<V>, val n: V, val dots: Int)
    private val faces = listOf(
        F(listOf(V(-1f,-1f,1f),V(1f,-1f,1f),V(1f,1f,1f),V(-1f,1f,1f)),V(0f,0f,1f),1),
        F(listOf(V(1f,-1f,-1f),V(-1f,-1f,-1f),V(-1f,1f,-1f),V(1f,1f,-1f)),V(0f,0f,-1f),6),
        F(listOf(V(1f,-1f,1f),V(1f,-1f,-1f),V(1f,1f,-1f),V(1f,1f,1f)),V(1f,0f,0f),2),
        F(listOf(V(-1f,-1f,-1f),V(-1f,-1f,1f),V(-1f,1f,1f),V(-1f,1f,-1f)),V(-1f,0f,0f),5),
        F(listOf(V(-1f,-1f,-1f),V(1f,-1f,-1f),V(1f,-1f,1f),V(-1f,-1f,1f)),V(0f,-1f,0f),3),
        F(listOf(V(-1f,1f,1f),V(1f,1f,1f),V(1f,1f,-1f),V(-1f,1f,-1f)),V(0f,1f,0f),4)
    )
    private var done: ((Int)->Unit)? = null

    fun roll(result: Int, onDone: (Int)->Unit) {
        if (busy) return
        busy = true
        done = onDone
        val start = floatArrayOf(ax, ay, az)
        val end = when(result) {
            1 -> floatArrayOf(0f,0f,0f)
            6 -> floatArrayOf(0f,PI.toFloat(),0f)
            2 -> floatArrayOf(0f,-PI.toFloat()/2,0f)
            5 -> floatArrayOf(0f,PI.toFloat()/2,0f)
            3 -> floatArrayOf(PI.toFloat()/2,0f,0f)
            else -> floatArrayOf(-PI.toFloat()/2,0f,0f)
        }
        val ex = end[0] + (2 + (Math.random()*2).toInt())*2f*PI.toFloat()
        val ey = end[1] + (2 + (Math.random()*2).toInt())*2f*PI.toFloat()
        val ez = end[2] + (1 + (Math.random()*2).toInt())*2f*PI.toFloat()
        ValueAnimator.ofFloat(0f,1f).apply {
            duration = 1100
            interpolator = DecelerateInterpolator(1.7f)
            addUpdateListener {
                val t = it.animatedValue as Float
                ax = start[0] + (ex-start[0])*t
                ay = start[1] + (ey-start[1])*t
                az = start[2] + (ez-start[2])*t
                invalidate()
                if (t >= 1f) {
                    ax=end[0]; ay=end[1]; az=end[2]; busy=false
                    invalidate(); done?.invoke(result); done=null
                }
            }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val cx=width/2f; val cy=height/2f-dp(8f)
        val s=min(width*.34f,height*.27f).coerceAtLeast(dp(68f))*.78f
        p.shader=RadialGradient(cx,cy,s*2f,intArrayOf(0x24C7A879,0x087F8A9B,0x00000000),
            floatArrayOf(0f,.58f,1f),Shader.TileMode.CLAMP)
        c.drawCircle(cx,cy,s*2f,p); p.shader=null
        p.color=0x55000000; p.maskFilter=BlurMaskFilter(dp(17f),BlurMaskFilter.Blur.NORMAL)
        c.drawOval(cx-s*.9f,cy+s*1.05f,cx+s*.9f,cy+s*1.34f,p); p.maskFilter=null

        val visible=faces.map { f -> Triple(f, f.v.map { project(rotate(it),cx,cy,s) }, rotate(f.n).z) }.sortedBy { it.third }
        for ((face, pts, depth) in visible) {
            if(depth < -.10f) continue
            path.reset(); path.moveTo(pts[0].x,pts[0].y)
            for(i in 1..3) path.lineTo(pts[i].x,pts[i].y)
            path.close()
            val shade=(.73f+depth*.18f).coerceIn(.48f,.96f)
            val base=mix(ivory,Color.rgb(166,157,141),1f-shade)
            p.style=Paint.Style.FILL
            p.shader=LinearGradient(pts.minOf{it.x},pts.minOf{it.y},pts.maxOf{it.x},pts.maxOf{it.y},
                mix(base,Color.WHITE,.12f),mix(base,Color.rgb(154,146,132),.16f),Shader.TileMode.CLAMP)
            c.drawPath(path,p); p.shader=null
            p.style=Paint.Style.STROKE; p.strokeWidth=dp(1f); p.color=0x887B756A.toInt()
            c.drawPath(path,p); p.style=Paint.Style.FILL
            drawPips(c,pts,face.dots,s*.30f)
        }
    }

    private fun drawPips(c: Canvas, q: List<PointF>, n: Int, radius: Float) {
        val coords=when(n) {
            1->listOf(.5f to .5f)
            2->listOf(.28f to .28f,.72f to .72f)
            3->listOf(.28f to .28f,.5f to .5f,.72f to .72f)
            4->listOf(.28f to .28f,.72f to .28f,.28f to .72f,.72f to .72f)
            5->listOf(.28f to .28f,.72f to .28f,.5f to .5f,.28f to .72f,.72f to .72f)
            else->listOf(.28f to .25f,.72f to .25f,.28f to .5f,.72f to .5f,.28f to .75f,.72f to .75f)
        }
        fun point(u:Float,v:Float):PointF {
            val x1=q[0].x+(q[1].x-q[0].x)*u; val y1=q[0].y+(q[1].y-q[0].y)*u
            val x2=q[3].x+(q[2].x-q[3].x)*u; val y2=q[3].y+(q[2].y-q[3].y)*u
            return PointF(x1+(x2-x1)*v,y1+(y2-y1)*v)
        }
        p.color=dark
        for((u,v) in coords) { val pt=point(u,v); c.drawCircle(pt.x,pt.y,radius*.095f,p) }
    }
    private fun rotate(v:V):V {
        val cx=cos(ax);val sx=sin(ax);val cy=cos(ay);val sy=sin(ay);val cz=cos(az);val sz=sin(az)
        val y=v.y*cx-v.z*sx; val z=v.y*sx+v.z*cx
        val x2=v.x*cy+z*sy; val z2=-v.x*sy+z*cy
        return V(x2*cz-y*sz,x2*sz+y*cz,z2)
    }
    private fun project(v:V,cx:Float,cy:Float,s:Float):PointF {
        val f=5.2f/(5.2f-v.z); return PointF(cx+v.x*s*f,cy+v.y*s*f)
    }
    private fun mix(a:Int,b:Int,t:Float):Int {
        val q=t.coerceIn(0f,1f)
        return Color.rgb((Color.red(a)+(Color.red(b)-Color.red(a))*q).toInt(),
            (Color.green(a)+(Color.green(b)-Color.green(a))*q).toInt(),
            (Color.blue(a)+(Color.blue(b)-Color.blue(a))*q).toInt())
    }
    private fun dp(v:Float)=v*resources.displayMetrics.density
}
