package com.example.myapplication.opengl

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    DIAMOND("Diamond"),
    TORUS_KNOT("Torus Knot"),
    SPHERE("Sphere"),
    TEAPOT("Teapot")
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
 * continuous time-based spin animation, complex mesh rendering, and interactive touch rotation.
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
    private lateinit var torusKnotMesh: MeshData
    private lateinit var sphereMesh: MeshData
    private lateinit var teapotMesh: MeshData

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
        torusKnotMesh = createTorusKnotMeshData()
        sphereMesh = createSphereMeshData()
        teapotMesh = createTeapotMeshData()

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
            GLShape.TORUS_KNOT -> torusKnotMesh
            GLShape.SPHERE -> sphereMesh
            GLShape.TEAPOT -> teapotMesh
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
 * Jetpack Compose Card component embedding the interactive 3D OpenGL view alongside shape, speed,
 * and full screen toggling controls.
 */
@Composable
fun OpenGLDemoCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selectedShape by remember { mutableStateOf(GLShape.CUBE) }
    var isPaused by remember { mutableStateOf(false) }
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) }
    var isFullScreen by remember { mutableStateOf(false) }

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

    // Full Screen Mode Overlay Dialog
    if (isFullScreen) {
        Dialog(
            onDismissRequest = { isFullScreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF090B10))
            ) {
                // Full Screen OpenGL Render Surface
                AndroidView(
                    factory = {
                        (glSurfaceView.parent as? ViewGroup)?.removeView(glSurfaceView)
                        glSurfaceView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Top Bar Controls Overlay
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "3D OpenGL Visualizer (Full Screen)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Touch & drag anywhere to rotate 3D mesh",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = Color.LightGray
                        )
                    }

                    Button(
                        onClick = { isFullScreen = false },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("✕ Exit Fullscreen")
                    }
                }

                // Bottom Bar Controls Overlay
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.75f))
                        .padding(16.dp)
                        .align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shape: ",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(GLShape.entries) { shape ->
                                FilterChip(
                                    selected = selectedShape == shape,
                                    onClick = { selectedShape = shape },
                                    label = { Text(shape.label) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    speedMultiplier = getNextSpeedMultiplier(speedMultiplier)
                                }
                            ) {
                                Text(formatSpeed(speedMultiplier), color = Color.White)
                            }
                        }

                        OutlinedButton(
                            onClick = { renderer.resetRotation() }
                        ) {
                            Text("↺ Reset", color = Color.White)
                        }
                    }
                }
            }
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
                Column {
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

                Button(
                    onClick = { isFullScreen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("⛶ Fullscreen")
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141722))
            ) {
                if (!isFullScreen) {
                    AndroidView(
                        factory = {
                            (glSurfaceView.parent as? ViewGroup)?.removeView(glSurfaceView)
                            glSurfaceView
                        },
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "OpenGL View Active in Fullscreen Mode",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.LightGray
                        )
                    }
                }
            }

            // Scrollable Shape Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Shape: ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(GLShape.entries) { shape ->
                        FilterChip(
                            selected = selectedShape == shape,
                            onClick = { selectedShape = shape },
                            label = { Text(shape.label) }
                        )
                    }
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
                            speedMultiplier = getNextSpeedMultiplier(speedMultiplier)
                        }
                    ) {
                        Text(formatSpeed(speedMultiplier))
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

// Speed helper functions

fun getNextSpeedMultiplier(current: Float): Float {
    val speeds = listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 5.0f)
    val currentIndex = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
    return if (currentIndex >= 0 && currentIndex < speeds.size - 1) {
        speeds[currentIndex + 1]
    } else {
        speeds[0]
    }
}

fun formatSpeed(speed: Float): String {
    return if (speed % 1.0f == 0f) "${speed.toInt()}x" else "${speed}x"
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

private fun hsvToRgb(hue: Float, saturation: Float, value: Float): FloatArray {
    val h = (hue % 360f) / 60f
    val c = value * saturation
    val x = c * (1f - kotlin.math.abs(h % 2f - 1f))
    val m = value - c

    var r = 0f
    var g = 0f
    var b = 0f
    when (h.toInt()) {
        0 -> { r = c; g = x; b = 0f }
        1 -> { r = x; g = c; b = 0f }
        2 -> { r = 0f; g = c; b = x }
        3 -> { r = 0f; g = x; b = c }
        4 -> { r = x; g = 0f; b = c }
        else -> { r = c; g = 0f; b = x }
    }
    return floatArrayOf(r + m, g + m, b + m)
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

private fun createTorusKnotMeshData(): MeshData {
    val segments = 80
    val sides = 8
    val tubeRadius = 0.22f
    val knotScale = 0.38f

    val totalVerts = (segments + 1) * (sides + 1)
    val positions = FloatArray(totalVerts * 3)
    val colors = FloatArray(totalVerts * 4)
    val normals = FloatArray(totalVerts * 3)

    var vIndex = 0
    for (i in 0..segments) {
        val u = (i.toFloat() / segments) * 2f * Math.PI.toFloat()

        val cx = knotScale * (kotlin.math.sin(u) + 2f * kotlin.math.sin(2f * u))
        val cy = knotScale * (kotlin.math.cos(u) - 2f * kotlin.math.cos(2f * u))
        val cz = knotScale * (-kotlin.math.sin(3f * u))

        val dx = knotScale * (kotlin.math.cos(u) + 4f * kotlin.math.cos(2f * u))
        val dy = knotScale * (-kotlin.math.sin(u) + 4f * kotlin.math.sin(2f * u))
        val dz = knotScale * (-3f * kotlin.math.cos(3f * u))

        var tx = dx
        var ty = dy
        var tz = dz
        val tLen = kotlin.math.sqrt(tx * tx + ty * ty + tz * tz)
        if (tLen > 0.0001f) { tx /= tLen; ty /= tLen; tz /= tLen }

        var nx = -ty
        var ny = tx
        var nz = 0f
        val nLen = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
        if (nLen < 0.0001f) { nx = 1f; ny = 0f; nz = 0f } else { nx /= nLen; ny /= nLen }

        val bx = ty * nz - tz * ny
        val by = tz * nx - tx * nz
        val bz = tx * ny - ty * nx

        val hue = (i.toFloat() / segments) * 360f
        val rgb = hsvToRgb(hue, 0.85f, 1.0f)

        for (j in 0..sides) {
            val v = (j.toFloat() / sides) * 2f * Math.PI.toFloat()
            val cosV = kotlin.math.cos(v)
            val sinV = kotlin.math.sin(v)

            val px = cx + tubeRadius * (cosV * nx + sinV * bx)
            val py = cy + tubeRadius * (cosV * ny + sinV * by)
            val pz = cz + tubeRadius * (cosV * nz + sinV * bz)

            val normX = cosV * nx + sinV * bx
            val normY = cosV * ny + sinV * by
            val normZ = cosV * nz + sinV * bz

            positions[vIndex * 3] = px
            positions[vIndex * 3 + 1] = py
            positions[vIndex * 3 + 2] = pz

            colors[vIndex * 4] = rgb[0]
            colors[vIndex * 4 + 1] = rgb[1]
            colors[vIndex * 4 + 2] = rgb[2]
            colors[vIndex * 4 + 3] = 1.0f

            normals[vIndex * 3] = normX
            normals[vIndex * 3 + 1] = normY
            normals[vIndex * 3 + 2] = normZ

            vIndex++
        }
    }

    val indicesList = mutableListOf<Short>()
    for (i in 0 until segments) {
        for (j in 0 until sides) {
            val current = (i * (sides + 1) + j).toShort()
            val next = (i * (sides + 1) + j + 1).toShort()
            val bottomCurrent = ((i + 1) * (sides + 1) + j).toShort()
            val bottomNext = ((i + 1) * (sides + 1) + j + 1).toShort()

            indicesList.add(current)
            indicesList.add(bottomCurrent)
            indicesList.add(next)

            indicesList.add(next)
            indicesList.add(bottomCurrent)
            indicesList.add(bottomNext)
        }
    }

    val indices = indicesList.toShortArray()
    return MeshData(
        vertexBuffer = floatBufferOf(positions),
        colorBuffer = floatBufferOf(colors),
        normalBuffer = floatBufferOf(normals),
        indexBuffer = shortBufferOf(indices),
        indexCount = indices.size
    )
}

private fun createSphereMeshData(): MeshData {
    val stacks = 20
    val slices = 20
    val radius = 1.15f

    val totalVerts = (stacks + 1) * (slices + 1)
    val positions = FloatArray(totalVerts * 3)
    val colors = FloatArray(totalVerts * 4)
    val normals = FloatArray(totalVerts * 3)

    var vIndex = 0
    for (i in 0..stacks) {
        val phi = (i.toFloat() / stacks) * Math.PI.toFloat()
        val sinPhi = kotlin.math.sin(phi)
        val cosPhi = kotlin.math.cos(phi)

        for (j in 0..slices) {
            val theta = (j.toFloat() / slices) * 2f * Math.PI.toFloat()
            val sinTheta = kotlin.math.sin(theta)
            val cosTheta = kotlin.math.cos(theta)

            val nx = sinPhi * cosTheta
            val ny = cosPhi
            val nz = sinPhi * sinTheta

            positions[vIndex * 3] = radius * nx
            positions[vIndex * 3 + 1] = radius * ny
            positions[vIndex * 3 + 2] = radius * nz

            normals[vIndex * 3] = nx
            normals[vIndex * 3 + 1] = ny
            normals[vIndex * 3 + 2] = nz

            val r = 0.2f + 0.7f * (nx + 1f) / 2f
            val g = 0.3f + 0.7f * (ny + 1f) / 2f
            val b = 0.5f + 0.5f * (nz + 1f) / 2f
            colors[vIndex * 4] = r
            colors[vIndex * 4 + 1] = g
            colors[vIndex * 4 + 2] = b
            colors[vIndex * 4 + 3] = 1.0f

            vIndex++
        }
    }

    val indicesList = mutableListOf<Short>()
    for (i in 0 until stacks) {
        for (j in 0 until slices) {
            val first = (i * (slices + 1) + j).toShort()
            val second = (first + slices + 1).toShort()

            indicesList.add(first)
            indicesList.add(second)
            indicesList.add((first + 1).toShort())

            indicesList.add((first + 1).toShort())
            indicesList.add(second)
            indicesList.add((second + 1).toShort())
        }
    }

    val indices = indicesList.toShortArray()
    return MeshData(
        vertexBuffer = floatBufferOf(positions),
        colorBuffer = floatBufferOf(colors),
        normalBuffer = floatBufferOf(normals),
        indexBuffer = shortBufferOf(indices),
        indexCount = indices.size
    )
}

private fun createTeapotMeshData(): MeshData {
    val objData = """
        v -0.3 0.6 0.0
        v -0.6 0.8 0.0
        v -0.8 0.6 0.0
        v -0.6 0.2 0.0
        v -0.4 0.1 0.0
        v 0.0 0.8 0.0
        v 0.2 1.0 0.0
        v -0.2 1.0 0.0
        v 0.6 0.4 0.0
        v 0.9 0.5 0.0
        v 0.8 0.2 0.0
        v 0.5 0.1 0.0
        v 0.0 -0.8 0.0
        v -0.6 -0.6 0.0
        v 0.6 -0.6 0.0
        v 0.0 0.0 0.8
        v 0.0 0.0 -0.8
        v -0.5 0.3 0.5
        v 0.5 0.3 0.5
        v -0.5 -0.3 0.5
        v 0.5 -0.3 0.5
        v -0.5 0.3 -0.5
        v 0.5 0.3 -0.5
        v -0.5 -0.3 -0.5
        v 0.5 -0.3 -0.5
        v 0.0 1.2 0.0
        v 0.0 -0.9 0.0

        f 6 26 7
        f 6 7 8
        f 6 8 26
        f 1 2 3
        f 1 3 4
        f 1 4 5
        f 9 10 11
        f 9 11 12
        f 6 18 19
        f 6 19 9
        f 9 21 20
        f 9 20 13
        f 13 20 14
        f 13 14 1
        f 1 18 6
        f 6 22 23
        f 6 23 9
        f 9 25 24
        f 9 24 13
        f 13 24 14
        f 13 14 1
        f 1 22 6
        f 18 20 21
        f 18 21 19
        f 22 24 25
        f 22 25 23
        f 14 27 15
        f 13 27 14
        f 15 27 13
    """.trimIndent()

    return parseObjString(objData)
}

private fun parseObjString(objText: String): MeshData {
    val tempPositions = mutableListOf<FloatArray>()
    val tempNormals = mutableListOf<FloatArray>()

    val outPositions = mutableListOf<Float>()
    val outColors = mutableListOf<Float>()
    val outNormals = mutableListOf<Float>()
    val outIndices = mutableListOf<Short>()

    var vertexCounter: Short = 0

    objText.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.startsWith("v ")) {
            val parts = line.split("\\s+".toRegex())
            if (parts.size >= 4) {
                tempPositions.add(floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
            }
        } else if (line.startsWith("vn ")) {
            val parts = line.split("\\s+".toRegex())
            if (parts.size >= 4) {
                tempNormals.add(floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
            }
        } else if (line.startsWith("f ")) {
            val parts = line.split("\\s+".toRegex()).drop(1)
            val faceVerts = parts.map { p ->
                val sub = p.split("/")
                val vIdx = sub[0].toInt().let { if (it < 0) tempPositions.size + it else it - 1 }
                val vnIdx = if (sub.size >= 3 && sub[2].isNotEmpty()) {
                    sub[2].toInt().let { if (it < 0) tempNormals.size + it else it - 1 }
                } else -1
                vIdx to vnIdx
            }

            for (i in 1 until faceVerts.size - 1) {
                val v0 = faceVerts[0]
                val v1 = faceVerts[i]
                val v2 = faceVerts[i + 1]

                if (v0.first in tempPositions.indices && v1.first in tempPositions.indices && v2.first in tempPositions.indices) {
                    val p0 = tempPositions[v0.first]
                    val p1 = tempPositions[v1.first]
                    val p2 = tempPositions[v2.first]

                    val autoNorm = if (v0.second in tempNormals.indices) {
                        tempNormals[v0.second]
                    } else {
                        computeNormal(p0, p1, p2)
                    }

                    listOf(p0, p1, p2).forEach { p ->
                        outPositions.add(p[0]); outPositions.add(p[1]); outPositions.add(p[2])
                        outColors.add(0.3f + 0.6f * (p[0] + 1f) / 2f)
                        outColors.add(0.4f + 0.5f * (p[1] + 1f) / 2f)
                        outColors.add(0.8f + 0.2f * (p[2] + 1f) / 2f)
                        outColors.add(1.0f)

                        outNormals.add(autoNorm[0]); outNormals.add(autoNorm[1]); outNormals.add(autoNorm[2])

                        outIndices.add(vertexCounter)
                        vertexCounter = (vertexCounter + 1).toShort()
                    }
                }
            }
        }
    }

    return MeshData(
        vertexBuffer = floatBufferOf(outPositions.toFloatArray()),
        colorBuffer = floatBufferOf(outColors.toFloatArray()),
        normalBuffer = floatBufferOf(outNormals.toFloatArray()),
        indexBuffer = shortBufferOf(outIndices.toShortArray()),
        indexCount = outIndices.size
    )
}
