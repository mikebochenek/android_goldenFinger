package com.example.myapplication.opengl

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Supported 3D shapes available in the animated OpenGL demo.
 */
enum class GLShape(val label: String) {
    CUBE("Cube"),
    PYRAMID("Pyramid"),
    DIAMOND("Diamond")
}

/**
 * Container holding OpenGL ES vertex, color, normal, and index buffers for rendering a 3D mesh.
 */
class MeshData(
    val vertexBuffer: FloatBuffer,
    val colorBuffer: FloatBuffer,
    val normalBuffer: FloatBuffer,
    val indexBuffer: ShortBuffer,
    val indexCount: Int
)

/**
 * OpenGL ES 2.0 Renderer that handles 3D object transformation matrices, lighting shaders,
 * continuous time-based spin animation, and interactive touch rotation.
 */
class SpinningObjectRenderer : GLSurfaceView.Renderer {
    @Volatile var currentShape: GLShape = GLShape.CUBE
    @Volatile var isPaused: Boolean = false
    @Volatile var speedMultiplier: Float = 1.0f

    @Volatile private var touchAngleX: Float = 0f
    @Volatile private var touchAngleY: Float = 0f

    private var autoAngleX: Float = 0f
    private var autoAngleY: Float = 0f
    private var lastTimeMs: Long = 0L

    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var program: Int = 0
    private var mvpMatrixHandle: Int = -1
    private var modelMatrixHandle: Int = -1
    private var positionHandle: Int = -1
    private var colorHandle: Int = -1
    private var normalHandle: Int = -1

    private lateinit var cubeMesh: MeshData
    private lateinit var pyramidMesh: MeshData
    private lateinit var diamondMesh: MeshData

    fun addTouchRotation(dx: Float, dy: Float) {
        touchAngleY += dx
        touchAngleX += dy
    }

    fun resetRotation() {
        touchAngleX = 0f
        touchAngleY = 0f
        autoAngleX = 0f
        autoAngleY = 0f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.08f, 0.09f, 0.14f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        val vertexShaderCode = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uModelMatrix;
            attribute vec4 aPosition;
            attribute vec4 aColor;
            attribute vec3 aNormal;
            varying vec4 vColor;
            varying vec3 vNormal;
            
            void main() {
                gl_Position = uMVPMatrix * aPosition;
                vColor = aColor;
                vNormal = mat3(uModelMatrix) * aNormal;
            }
        """.trimIndent()

        val fragmentShaderCode = """
            precision mediump float;
            varying vec4 vColor;
            varying vec3 vNormal;
            
            void main() {
                vec3 normal = normalize(vNormal);
                vec3 lightDir = normalize(vec3(0.6, 0.8, 1.2));
                float diff = max(dot(normal, lightDir), 0.35);
                gl_FragColor = vec4(vColor.rgb * diff, vColor.a);
            }
        """.trimIndent()

        program = createProgram(vertexShaderCode, fragmentShaderCode)
        mvpMatrixHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        modelMatrixHandle = GLES20.glGetUniformLocation(program, "uModelMatrix")
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        colorHandle = GLES20.glGetAttribLocation(program, "aColor")
        normalHandle = GLES20.glGetAttribLocation(program, "aNormal")

        cubeMesh = createCubeMeshData()
        pyramidMesh = createPyramidMeshData()
        diamondMesh = createDiamondMeshData()

        lastTimeMs = SystemClock.uptimeMillis()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, 45f, aspect, 1f, 20f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val currentTime = SystemClock.uptimeMillis()
        val deltaMs = currentTime - lastTimeMs
        lastTimeMs = currentTime

        if (!isPaused && deltaMs > 0) {
            autoAngleY += (deltaMs * 0.04f * speedMultiplier) % 360f
            autoAngleX += (deltaMs * 0.025f * speedMultiplier) % 360f
        }

        Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, 4.5f, 0f, 0f, 0f, 0f, 1f, 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        val totalAngleX = autoAngleX + touchAngleX
        val totalAngleY = autoAngleY + touchAngleY
        Matrix.rotateM(modelMatrix, 0, totalAngleY, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, totalAngleX, 1f, 0f, 0f)

        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)

        GLES20.glUseProgram(program)

        val activeMesh = when (currentShape) {
            GLShape.CUBE -> cubeMesh
            GLShape.PYRAMID -> pyramidMesh
            GLShape.DIAMOND -> diamondMesh
        }

        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 3 * 4, activeMesh.vertexBuffer)

        GLES20.glEnableVertexAttribArray(colorHandle)
        GLES20.glVertexAttribPointer(colorHandle, 4, GLES20.GL_FLOAT, false, 4 * 4, activeMesh.colorBuffer)

        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, 3 * 4, activeMesh.normalBuffer)

        GLES20.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(modelMatrixHandle, 1, false, modelMatrix, 0)

        GLES20.glDrawElements(GLES20.GL_TRIANGLES, activeMesh.indexCount, GLES20.GL_UNSIGNED_SHORT, activeMesh.indexBuffer)

        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(colorHandle)
        GLES20.glDisableVertexAttribArray(normalHandle)
    }

    private fun createProgram(vCode: String, fCode: String): Int {
        val vShader = loadShader(GLES20.GL_VERTEX_SHADER, vCode)
        val fShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fCode)
        return GLES20.glCreateProgram().also { p ->
            GLES20.glAttachShader(p, vShader)
            GLES20.glAttachShader(p, fShader)
            GLES20.glLinkProgram(p)
        }
    }

    private fun loadShader(type: Int, code: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
        }
    }
}

/**
 * Custom [GLSurfaceView] capturing touch gestures for 3D object rotation.
 */
class SpinningGLSurfaceView(context: Context, val renderer: SpinningObjectRenderer) : GLSurfaceView(context) {
    private var previousX: Float = 0f
    private var previousY: Float = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                previousX = x
                previousY = y
                performClick()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = x - previousX
                val dy = y - previousY
                renderer.addTouchRotation(dx * 0.5f, dy * 0.5f)
                previousX = x
                previousY = y
            }
        }
        return true
    }
}

/**
 * Jetpack Compose Card component embedding the interactive 3D OpenGL view alongside shape and speed controls.
 */
@Composable
fun OpenGLDemoCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selectedShape by remember { mutableStateOf(GLShape.CUBE) }
    var isPaused by remember { mutableStateOf(false) }
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) }

    val renderer = remember { SpinningObjectRenderer() }
    val glSurfaceView = remember(context) { SpinningGLSurfaceView(context, renderer) }

    renderer.currentShape = selectedShape
    renderer.isPaused = isPaused
    renderer.speedMultiplier = speedMultiplier

    DisposableEffect(glSurfaceView) {
        glSurfaceView.onResume()
        onDispose {
            glSurfaceView.onPause()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "3D OpenGL Visualizer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Drag to rotate in 3D",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141722))
            ) {
                AndroidView(
                    factory = { glSurfaceView },
                    modifier = Modifier.matchParentSize()
                )
            }

            // Shape Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Shape:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                GLShape.entries.forEach { shape ->
                    FilterChip(
                        selected = selectedShape == shape,
                        onClick = { selectedShape = shape },
                        label = { Text(shape.label) }
                    )
                }
            }

            // Controls Row (Pause/Play, Speed, Reset)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { isPaused = !isPaused },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPaused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                    ) {
                        Text(if (isPaused) "▶ Play" else "⏸ Pause")
                    }

                    OutlinedButton(
                        onClick = {
                            speedMultiplier = when (speedMultiplier) {
                                1.0f -> 2.0f
                                2.0f -> 0.5f
                                else -> 1.0f
                            }
                        }
                    ) {
                        Text("${speedMultiplier}x")
                    }
                }

                OutlinedButton(
                    onClick = { renderer.resetRotation() }
                ) {
                    Text("↺ Reset")
                }
            }
        }
    }
}

// Mesh creation helper functions

private fun floatBufferOf(data: FloatArray): FloatBuffer {
    return ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(data)
            position(0)
        }
}

private fun shortBufferOf(data: ShortArray): ShortBuffer {
    return ByteBuffer.allocateDirect(data.size * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
        .apply {
            put(data)
            position(0)
        }
}

private fun computeNormal(p0: FloatArray, p1: FloatArray, p2: FloatArray): FloatArray {
    val ax = p1[0] - p0[0]
    val ay = p1[1] - p0[1]
    val az = p1[2] - p0[2]

    val bx = p2[0] - p0[0]
    val by = p2[1] - p0[1]
    val bz = p2[2] - p0[2]

    var nx = ay * bz - az * by
    var ny = az * bx - ax * bz
    var nz = ax * by - ay * bx

    val length = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
    if (length > 0.0001f) {
        nx /= length
        ny /= length
        nz /= length
    }
    return floatArrayOf(nx, ny, nz)
}

private fun createCubeMeshData(): MeshData {
    val positions = floatArrayOf(
        // Front face (Z = +1.0)
        -1.0f, -1.0f,  1.0f,   1.0f, -1.0f,  1.0f,   1.0f,  1.0f,  1.0f,  -1.0f,  1.0f,  1.0f,
        // Back face (Z = -1.0)
         1.0f, -1.0f, -1.0f,  -1.0f, -1.0f, -1.0f,  -1.0f,  1.0f, -1.0f,   1.0f,  1.0f, -1.0f,
        // Top face (Y = +1.0)
        -1.0f,  1.0f,  1.0f,   1.0f,  1.0f,  1.0f,   1.0f,  1.0f, -1.0f,  -1.0f,  1.0f, -1.0f,
        // Bottom face (Y = -1.0)
        -1.0f, -1.0f, -1.0f,   1.0f, -1.0f, -1.0f,   1.0f, -1.0f,  1.0f,  -1.0f, -1.0f,  1.0f,
        // Right face (X = +1.0)
         1.0f, -1.0f,  1.0f,   1.0f, -1.0f, -1.0f,   1.0f,  1.0f, -1.0f,   1.0f,  1.0f,  1.0f,
        // Left face (X = -1.0)
        -1.0f, -1.0f, -1.0f,  -1.0f, -1.0f,  1.0f,  -1.0f,  1.0f,  1.0f,  -1.0f,  1.0f, -1.0f
    )

    val faceColors = arrayOf(
        floatArrayOf(0.1f, 0.8f, 1.0f, 1.0f),  // Cyan
        floatArrayOf(1.0f, 0.35f, 0.4f, 1.0f), // Coral Red
        floatArrayOf(0.2f, 0.95f, 0.5f, 1.0f), // Emerald Green
        floatArrayOf(1.0f, 0.8f, 0.2f, 1.0f),  // Amber Gold
        floatArrayOf(0.7f, 0.35f, 1.0f, 1.0f), // Purple
        floatArrayOf(1.0f, 0.55f, 0.1f, 1.0f)  // Orange
    )

    val colors = FloatArray(24 * 4)
    for (f in 0 until 6) {
        val c = faceColors[f]
        for (v in 0 until 4) {
            val idx = (f * 4 + v) * 4
            colors[idx] = c[0]
            colors[idx + 1] = c[1]
            colors[idx + 2] = c[2]
            colors[idx + 3] = c[3]
        }
    }

    val normals = FloatArray(24 * 3)
    val indices = ShortArray(36)

    for (f in 0 until 6) {
        val vOffset = f * 4
        val p0 = floatArrayOf(positions[vOffset * 3], positions[vOffset * 3 + 1], positions[vOffset * 3 + 2])
        val p1 = floatArrayOf(positions[(vOffset + 1) * 3], positions[(vOffset + 1) * 3 + 1], positions[(vOffset + 1) * 3 + 2])
        val p2 = floatArrayOf(positions[(vOffset + 2) * 3], positions[(vOffset + 2) * 3 + 1], positions[(vOffset + 2) * 3 + 2])
        val norm = computeNormal(p0, p1, p2)

        for (v in 0 until 4) {
            val nIdx = (vOffset + v) * 3
            normals[nIdx] = norm[0]
            normals[nIdx + 1] = norm[1]
            normals[nIdx + 2] = norm[2]
        }

        val iOffset = f * 6
        indices[iOffset] = (vOffset + 0).toShort()
        indices[iOffset + 1] = (vOffset + 1).toShort()
        indices[iOffset + 2] = (vOffset + 2).toShort()
        indices[iOffset + 3] = (vOffset + 0).toShort()
        indices[iOffset + 4] = (vOffset + 2).toShort()
        indices[iOffset + 5] = (vOffset + 3).toShort()
    }

    return MeshData(
        vertexBuffer = floatBufferOf(positions),
        colorBuffer = floatBufferOf(colors),
        normalBuffer = floatBufferOf(normals),
        indexBuffer = shortBufferOf(indices),
        indexCount = indices.size
    )
}

private fun createPyramidMeshData(): MeshData {
    val apex = floatArrayOf(0f, 1.25f, 0f)
    val b0 = floatArrayOf(-1.0f, -1.0f,  1.0f)
    val b1 = floatArrayOf( 1.0f, -1.0f,  1.0f)
    val b2 = floatArrayOf( 1.0f, -1.0f, -1.0f)
    val b3 = floatArrayOf(-1.0f, -1.0f, -1.0f)

    val triangles = listOf(
        Triple(apex, b0, b1) to floatArrayOf(1.0f, 0.3f, 0.35f, 1.0f),  // Front: Red
        Triple(apex, b1, b2) to floatArrayOf(0.25f, 0.9f, 0.45f, 1.0f), // Right: Green
        Triple(apex, b2, b3) to floatArrayOf(0.25f, 0.6f, 1.0f, 1.0f),  // Back: Blue
        Triple(apex, b3, b0) to floatArrayOf(1.0f, 0.85f, 0.2f, 1.0f),  // Left: Yellow
        Triple(b0, b3, b2) to floatArrayOf(0.75f, 0.35f, 0.95f, 1.0f),  // Bottom T1: Magenta
        Triple(b0, b2, b1) to floatArrayOf(0.75f, 0.35f, 0.95f, 1.0f)   // Bottom T2: Magenta
    )

    val positions = FloatArray(triangles.size * 3 * 3)
    val colors = FloatArray(triangles.size * 3 * 4)
    val normals = FloatArray(triangles.size * 3 * 3)
    val indices = ShortArray(triangles.size * 3)

    triangles.forEachIndexed { t, (tri, col) ->
        val (p0, p1, p2) = tri
        val norm = computeNormal(p0, p1, p2)

        val verts = listOf(p0, p1, p2)
        verts.forEachIndexed { v, p ->
            val vIndex = t * 3 + v
            positions[vIndex * 3] = p[0]
            positions[vIndex * 3 + 1] = p[1]
            positions[vIndex * 3 + 2] = p[2]

            colors[vIndex * 4] = col[0]
            colors[vIndex * 4 + 1] = col[1]
            colors[vIndex * 4 + 2] = col[2]
            colors[vIndex * 4 + 3] = col[3]

            normals[vIndex * 3] = norm[0]
            normals[vIndex * 3 + 1] = norm[1]
            normals[vIndex * 3 + 2] = norm[2]

            indices[vIndex] = vIndex.toShort()
        }
    }

    return MeshData(
        vertexBuffer = floatBufferOf(positions),
        colorBuffer = floatBufferOf(colors),
        normalBuffer = floatBufferOf(normals),
        indexBuffer = shortBufferOf(indices),
        indexCount = indices.size
    )
}

private fun createDiamondMeshData(): MeshData {
    val top = floatArrayOf(0f, 1.35f, 0f)
    val bot = floatArrayOf(0f, -1.35f, 0f)
    val m0 = floatArrayOf(-1.0f, 0f,  1.0f)
    val m1 = floatArrayOf( 1.0f, 0f,  1.0f)
    val m2 = floatArrayOf( 1.0f, 0f, -1.0f)
    val m3 = floatArrayOf(-1.0f, 0f, -1.0f)

    val triangles = listOf(
        Triple(top, m0, m1) to floatArrayOf(0.1f, 0.85f, 1.0f, 1.0f),  // Top-Front: Cyan
        Triple(top, m1, m2) to floatArrayOf(0.9f, 0.3f, 0.9f, 1.0f),   // Top-Right: Magenta
        Triple(top, m2, m3) to floatArrayOf(0.3f, 0.95f, 0.4f, 1.0f),  // Top-Back: Green
        Triple(top, m3, m0) to floatArrayOf(1.0f, 0.6f, 0.15f, 1.0f),  // Top-Left: Orange
        Triple(bot, m1, m0) to floatArrayOf(0.65f, 0.35f, 1.0f, 1.0f), // Bot-Front: Purple
        Triple(bot, m2, m1) to floatArrayOf(1.0f, 0.8f, 0.2f, 1.0f),   // Bot-Right: Gold
        Triple(bot, m3, m2) to floatArrayOf(1.0f, 0.4f, 0.5f, 1.0f),   // Bot-Back: Coral
        Triple(bot, m0, m3) to floatArrayOf(0.25f, 0.7f, 1.0f, 1.0f)   // Bot-Left: Sky Blue
    )

    val positions = FloatArray(triangles.size * 3 * 3)
    val colors = FloatArray(triangles.size * 3 * 4)
    val normals = FloatArray(triangles.size * 3 * 3)
    val indices = ShortArray(triangles.size * 3)

    triangles.forEachIndexed { t, (tri, col) ->
        val (p0, p1, p2) = tri
        val norm = computeNormal(p0, p1, p2)

        val verts = listOf(p0, p1, p2)
        verts.forEachIndexed { v, p ->
            val vIndex = t * 3 + v
            positions[vIndex * 3] = p[0]
            positions[vIndex * 3 + 1] = p[1]
            positions[vIndex * 3 + 2] = p[2]

            colors[vIndex * 4] = col[0]
            colors[vIndex * 4 + 1] = col[1]
            colors[vIndex * 4 + 2] = col[2]
            colors[vIndex * 4 + 3] = col[3]

            normals[vIndex * 3] = norm[0]
            normals[vIndex * 3 + 1] = norm[1]
            normals[vIndex * 3 + 2] = norm[2]

            indices[vIndex] = vIndex.toShort()
        }
    }

    return MeshData(
        vertexBuffer = floatBufferOf(positions),
        colorBuffer = floatBufferOf(colors),
        normalBuffer = floatBufferOf(normals),
        indexBuffer = shortBufferOf(indices),
        indexCount = indices.size
    )
}
