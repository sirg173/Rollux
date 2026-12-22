package com.rollux.app

import android.animation.ValueAnimator
import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.animation.LinearInterpolator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.security.SecureRandom
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

/** Opaque, lit 3D dice rendered as actual geometry with concave pip bowls. */
class DiceView(context: Context) : GLSurfaceView(context) {
    private data class Die(var ax: Float = -24f, var ay: Float = 34f, var az: Float = -9f,
        var x: Float = 0f, var lift: Float = 0f)
    private val rng = SecureRandom()
    private val dice = mutableListOf(Die())
    private var animator: ValueAnimator? = null
    private lateinit var renderer: DiceRenderer

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(android.graphics.PixelFormat.OPAQUE)
        preserveEGLContextOnPause = true
        renderer = DiceRenderer()
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setDiceCount(count: Int) {
        animator?.cancel()
        dice.clear()
        repeat(count.coerceIn(1, 5)) { dice.add(Die(phaseAngle(), phaseAngle(), phaseAngle())) }
        publish()
    }

    fun roll(results: List<Int>, onDone: (List<Int>) -> Unit) {
        if (animator?.isRunning == true) return
        val values = results.take(dice.size).map { it.coerceIn(1, 6) }
        if (values.size != dice.size) return
        val starts = dice.map { floatArrayOf(it.ax, it.ay, it.az) }
        val ends = values.map { finalAngles(it) }
        val turns = dice.map { floatArrayOf(1440f + rng.nextInt(1080), 1440f + rng.nextInt(1080), 1080f + rng.nextInt(1080)) }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3200L
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                dice.forEachIndexed { i, d ->
                    val arc = sin(t * PI * 5.2 + i * .8).toFloat().absoluteValue * (1f-t).pow(1.25f)
                    d.lift = arc * .62f
                    d.x = sin(t * PI * 2.8 + i).toFloat() * .18f * sin(PI.toFloat()*t)
                    val spin = 1f - (1f-t).pow(2.2f)
                    d.ax = starts[i][0] + (ends[i][0]-starts[i][0]+turns[i][0])*spin
                    d.ay = starts[i][1] + (ends[i][1]-starts[i][1]+turns[i][1])*spin
                    d.az = starts[i][2] + (ends[i][2]-starts[i][2]+turns[i][2])*spin
                }
                publish()
                if (t >= 1f) {
                    dice.forEachIndexed { i,d -> d.ax=ends[i][0]; d.ay=ends[i][1]; d.az=ends[i][2]; d.lift=0f; d.x=0f }
                    publish()
                    animator = null
                    onDone(values)
                }
            }
            start()
        }
    }

    private fun publish() {
        if (::renderer.isInitialized) {
            renderer.update(dice.map { floatArrayOf(it.ax,it.ay,it.az,it.x,it.lift) })
            requestRender()
        }
    }
    private fun phaseAngle() = rng.nextFloat()*360f
    private fun finalAngles(v:Int) = when(v) {
        1 -> floatArrayOf(0f,0f,0f)
        6 -> floatArrayOf(0f,180f,0f)
        2 -> floatArrayOf(0f,-90f,0f)
        5 -> floatArrayOf(0f,90f,0f)
        3 -> floatArrayOf(-90f,0f,0f)
        else -> floatArrayOf(90f,0f,0f)
    }

    override fun onPause() { animator?.pause(); super.onPause() }
    override fun onResume() { super.onResume(); animator?.resume() }

    private class Mesh(val data: FloatArray) {
        val buffer: FloatBuffer = ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }
        val count = data.size/6
    }

    private class DiceRenderer : GLSurfaceView.Renderer {
        @Volatile private var poses = listOf(floatArrayOf(-24f,34f,-9f,0f,0f))
        private var program = 0
        private var cube: Mesh? = null
        private var pipMeshes = emptyList<Mesh>()
        private var shadow: Mesh? = null
        private var width=1; private var height=1
        private var viewWidth=4.4f; private var viewHeight=5.0f
        private val shadowModel=FloatArray(16)
        private val projection=FloatArray(16); private val view=FloatArray(16)
        private val model=FloatArray(16); private val vp=FloatArray(16); private val mvp=FloatArray(16)
        private val normalMatrix=FloatArray(16)
        private val vertexShader = """
            uniform mat4 uMvp; uniform mat4 uModel;
            attribute vec3 aPosition; attribute vec3 aNormal;
            varying vec3 vNormal; varying vec3 vWorld;
            void main(){ vec4 w=uModel*vec4(aPosition,1.0); vWorld=w.xyz;
              vNormal=mat3(uModel)*aNormal; gl_Position=uMvp*vec4(aPosition,1.0); }
        """
        private val fragmentShader = """
            precision mediump float; uniform vec3 uColor; uniform float uAmbient;
            varying vec3 vNormal; varying vec3 vWorld;
            void main(){ vec3 n=normalize(vNormal); vec3 l=normalize(vec3(-0.45,-0.65,0.82));
              float d=max(dot(n,l),0.0); vec3 v=normalize(vec3(0.0,0.0,4.0)-vWorld);
              vec3 h=normalize(l+v); float s=pow(max(dot(n,h),0.0),30.0)*0.20;
              vec3 c=uColor*(uAmbient+0.58*d)+vec3(s);
              gl_FragColor=vec4(c,1.0); }
        """

        fun update(value: List<FloatArray>) { poses=value }
        override fun onSurfaceCreated(gl:GL10?, config:EGLConfig?) {
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glClearColor(0.098f,0.11f,0.133f,1f)
            program=link(vertexShader,fragmentShader)
            cube=makeRoundedCube()
            pipMeshes=makePips()
            shadow=makeShadow()
        }
        override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int) {
            width=w.coerceAtLeast(1); height=h.coerceAtLeast(1); GLES20.glViewport(0,0,width,height)
            val aspect=width.toFloat()/height
            viewWidth=max(4.4f,4.4f*aspect)
            viewHeight=viewWidth/aspect
            Matrix.orthoM(projection,0,-viewWidth/2f,viewWidth/2f,-viewHeight/2f,viewHeight/2f,1f,30f)
            Matrix.setLookAtM(view,0,0f,0f,8.2f,0f,0f,0f,0f,1f,0f)
            Matrix.multiplyMM(vp,0,projection,0,view,0)
        }
        override fun onDrawFrame(gl:GL10?) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            val snapshot=poses
            val n=snapshot.size
            val cols=if(n<=2)n else 2
            val rows=(n+cols-1)/cols
            val unitScale=minOf(.78f,(viewWidth-.35f)/(2f*cols),(viewHeight-.35f)/((rows-1)*1.85f+2f))
            val ratio=unitScale/.78f
            snapshot.forEachIndexed { i,p ->
                val col=i%cols; val row=i/cols
                val spacingX=if(cols==1)0f else 2.0f*ratio
                val spacingY=if(rows==1)0f else 1.85f*ratio
                val centerX=(col-(cols-1)/2f)*spacingX+p[3]*ratio
                val centerY=((rows-1)/2f-row)*spacingY+p[4]*.55f*ratio
                Matrix.setIdentityM(shadowModel,0)
                Matrix.translateM(shadowModel,0,centerX,centerY-unitScale*1.10f,-.82f)
                Matrix.scaleM(shadowModel,0,unitScale,unitScale,unitScale)
                draw(shadow!!,shadowModel,floatArrayOf(.035f,.035f,.04f),.8f,false)
                Matrix.setIdentityM(model,0)
                Matrix.translateM(model,0,centerX,centerY,0f)
                Matrix.rotateM(model,0,p[0],1f,0f,0f)
                Matrix.rotateM(model,0,p[1],0f,1f,0f)
                Matrix.rotateM(model,0,p[2],0f,0f,1f)
                Matrix.scaleM(model,0,unitScale,unitScale,unitScale)
                draw(cube!!,model,floatArrayOf(.91f,.875f,.80f),.48f,true)
                pipMeshes.forEach { draw(it,model,floatArrayOf(.075f,.067f,.055f),.34f,true) }
            }
        }

        private fun draw(mesh:Mesh,transform:FloatArray,color:FloatArray,ambient:Float,depth:Boolean) {
            Matrix.multiplyMM(mvp,0,vp,0,transform,0)
            GLES20.glUseProgram(program)
            val pos=GLES20.glGetAttribLocation(program,"aPosition")
            val norm=GLES20.glGetAttribLocation(program,"aNormal")
            val uMvp=GLES20.glGetUniformLocation(program,"uMvp")
            val uModel=GLES20.glGetUniformLocation(program,"uModel")
            GLES20.glUniformMatrix4fv(uMvp,1,false,mvp,0)
            GLES20.glUniformMatrix4fv(uModel,1,false,transform,0)
            GLES20.glUniform3fv(GLES20.glGetUniformLocation(program,"uColor"),1,color,0)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program,"uAmbient"),ambient)
            mesh.buffer.position(0); GLES20.glEnableVertexAttribArray(pos)
            GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,24,mesh.buffer)
            mesh.buffer.position(3); GLES20.glEnableVertexAttribArray(norm)
            GLES20.glVertexAttribPointer(norm,3,GLES20.GL_FLOAT,false,24,mesh.buffer)
            if(!depth) GLES20.glDepthMask(false)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.count)
            if(!depth) GLES20.glDepthMask(true)
            GLES20.glDisableVertexAttribArray(pos); GLES20.glDisableVertexAttribArray(norm)
        }

        private fun makeRoundedCube():Mesh {
            val out=ArrayList<Float>()
            val faces=listOf(
                Face(floatArrayOf(0f,0f,1f),floatArrayOf(1f,0f,0f),floatArrayOf(0f,1f,0f),1),
                Face(floatArrayOf(0f,0f,-1f),floatArrayOf(-1f,0f,0f),floatArrayOf(0f,1f,0f),6),
                Face(floatArrayOf(1f,0f,0f),floatArrayOf(0f,0f,-1f),floatArrayOf(0f,1f,0f),2),
                Face(floatArrayOf(-1f,0f,0f),floatArrayOf(0f,0f,1f),floatArrayOf(0f,1f,0f),5),
                Face(floatArrayOf(0f,1f,0f),floatArrayOf(1f,0f,0f),floatArrayOf(0f,0f,-1f),4),
                Face(floatArrayOf(0f,-1f,0f),floatArrayOf(1f,0f,0f),floatArrayOf(0f,0f,1f),3))
            val steps=18
            faces.forEach { f ->
                fun vertex(u:Float,v:Float):FloatArray {
                    val raw=floatArrayOf(f.n[0]+u*f.u[0]+v*f.v[0],f.n[1]+u*f.u[1]+v*f.v[1],f.n[2]+u*f.u[2]+v*f.v[2])
                    val inner=raw.map { it.coerceIn(-.79f,.79f) }
                    val delta=FloatArray(3){raw[it]-inner[it]}
                    val len=sqrt(delta.sumOf{(it*it).toDouble()}).toFloat().coerceAtLeast(.0001f)
                    val normal=FloatArray(3){delta[it]/len}
                    return FloatArray(6){k->if(k<3) inner[k]+normal[k]*.21f else normal[k-3]}
                }
                val grid=Array(steps+1){y->Array(steps+1){x->vertex(-1f+2f*x/steps,-1f+2f*y/steps)}}
                for(y in 0 until steps) for(x in 0 until steps) {
                    addTri(out,grid[y][x],grid[y][x+1],grid[y+1][x+1]); addTri(out,grid[y][x],grid[y+1][x+1],grid[y+1][x])
                }
            }
            return Mesh(out.toFloatArray())
        }
        private data class Face(val n:FloatArray,val u:FloatArray,val v:FloatArray,val value:Int)

        private fun makePips():List<Mesh> {
            val out=ArrayList<Float>()
            val faces=listOf(
                Face(floatArrayOf(0f,0f,1f),floatArrayOf(1f,0f,0f),floatArrayOf(0f,1f,0f),1),
                Face(floatArrayOf(0f,0f,-1f),floatArrayOf(-1f,0f,0f),floatArrayOf(0f,1f,0f),6),
                Face(floatArrayOf(1f,0f,0f),floatArrayOf(0f,0f,-1f),floatArrayOf(0f,1f,0f),2),
                Face(floatArrayOf(-1f,0f,0f),floatArrayOf(0f,0f,1f),floatArrayOf(0f,1f,0f),5),
                Face(floatArrayOf(0f,1f,0f),floatArrayOf(1f,0f,0f),floatArrayOf(0f,0f,-1f),4),
                Face(floatArrayOf(0f,-1f,0f),floatArrayOf(1f,0f,0f),floatArrayOf(0f,0f,1f),3))
            faces.forEach { f ->
                val coords=when(f.value) {
                    1->listOf(0f to 0f)
                    2->listOf(-.48f to -.48f,.48f to .48f)
                    3->listOf(-.48f to -.48f,0f to 0f,.48f to .48f)
                    4->listOf(-.48f to -.48f,.48f to -.48f,-.48f to .48f,.48f to .48f)
                    5->listOf(-.48f to -.48f,.48f to -.48f,0f to 0f,-.48f to .48f,.48f to .48f)
                    else->listOf(-.48f to -.55f,.48f to -.55f,-.48f to 0f,.48f to 0f,-.48f to .55f,.48f to .55f)
                }
                coords.forEach { (u,v) ->
                    val center=1.005f
                    val radius=.205f
                    val rings=8; val seg=28
                    for(r in 0 until rings) for(a in 0 until seg) {
                        val t0=r.toFloat()/rings; val t1=(r+1f)/rings
                        val q0=a*2f*PI.toFloat()/seg; val q1=(a+1)*2f*PI.toFloat()/seg
                        fun bowl(t:Float,q:Float):FloatArray {
                            val radial=t*radius
                            val depth=.075f*(1f-t*t)
                            val du=radial*cos(q).toFloat(); val dv=radial*sin(q).toFloat()
                            val p=FloatArray(3){k->f.n[k]*(center-depth)+f.u[k]*(u+du)+f.v[k]*(v+dv)}
                            val slope=.11f*t/radius
                            val normal=FloatArray(3){k->f.n[k]+f.u[k]*slope*cos(q).toFloat()+f.v[k]*slope*sin(q).toFloat()}
                            val len=sqrt(normal.sumOf{(it*it).toDouble()}).toFloat()
                            return FloatArray(6){k->if(k<3)p[k] else normal[k-3]/len}
                        }
                        addTri(out,bowl(t0,q0),bowl(t1,q0),bowl(t1,q1))
                        addTri(out,bowl(t0,q0),bowl(t1,q1),bowl(t0,q1))
                    }
                }
            }
            return listOf(Mesh(out.toFloatArray()))
        }
        private fun makeShadow():Mesh {
            val a=ArrayList<Float>(); val seg=48
            for(i in 0 until seg) {
                val q0=i*2f*PI.toFloat()/seg; val q1=(i+1)*2f*PI.toFloat()/seg
                fun p(q:Float)=floatArrayOf(cos(q)*1.12f,sin(q)*.34f,0f,0f,0f,1f)
                addTri(a,floatArrayOf(0f,0f,0f,0f,0f,1f),p(q0),p(q1))
            }
            return Mesh(a.toFloatArray())
        }
        private fun addTri(out:MutableList<Float>,a:FloatArray,b:FloatArray,c:FloatArray) {
            listOf(a,b,c).forEach { v->v.forEach { out.add(it) } }
        }
        private fun compile(type:Int,src:String):Int {
            val s=GLES20.glCreateShader(type); GLES20.glShaderSource(s,src); GLES20.glCompileShader(s)
            val ok=IntArray(1); GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0)
            if(ok[0]==0) throw IllegalStateException(GLES20.glGetShaderInfoLog(s))
            return s
        }
        private fun link(v:String,f:String):Int {
            val p=GLES20.glCreateProgram(); GLES20.glAttachShader(p,compile(GLES20.GL_VERTEX_SHADER,v))
            GLES20.glAttachShader(p,compile(GLES20.GL_FRAGMENT_SHADER,f)); GLES20.glLinkProgram(p)
            val ok=IntArray(1); GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,ok,0)
            if(ok[0]==0) throw IllegalStateException(GLES20.glGetProgramInfoLog(p))
            return p
        }
    }
}
