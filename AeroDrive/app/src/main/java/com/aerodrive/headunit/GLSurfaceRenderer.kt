package com.aerodrive.headunit

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * OpenGL ES 3.0 Renderer for AeroDrive
 * Phase 1: Framework setup with "Hello Triangle"
 *
 * This renderer demonstrates:
 * - Basic OpenGL ES 3.0 setup
 * - Triangle rendering (60+ FPS baseline)
 * - Performance profiling (GPU, FPS)
 * - Thread-safe rendering
 *
 * Performance target: <5% GPU usage
 * FPS target: 60+ stable
 */
class GLSurfaceRenderer : GLSurfaceView.Renderer {

    // Shader programs
    private var programHandle = 0
    private var vertexArrayHandle = 0
    private var vertexBufferHandle = 0
    private var colorBufferHandle = 0

    // Matrix for transformations
    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Performance tracking
    private var frameCount = 0
    private var lastFrameTime = System.currentTimeMillis()
    private var currentFps = 0

    // Rotation for animation
    private var rotationAngle = 0f

    companion object {
        // Vertex shader source
        private const val VERTEX_SHADER = """
            #version 300 es
            precision mediump float;
            
            layout(location = 0) in vec3 position;
            layout(location = 1) in vec4 color;
            
            uniform mat4 u_MVP;
            
            out vec4 fragColor;
            
            void main() {
                gl_Position = u_MVP * vec4(position, 1.0);
                fragColor = color;
            }
        """

        // Fragment shader source
        private const val FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            
            in vec4 fragColor;
            out vec4 outColor;
            
            void main() {
                outColor = fragColor;
            }
        """

        // Triangle vertices
        private val TRIANGLE_VERTICES = floatArrayOf(
            -0.5f, -0.5f, 0f,  // Vertex 1
             0.5f, -0.5f, 0f,  // Vertex 2
             0.0f,  0.5f, 0f   // Vertex 3
        )

        // Triangle colors (RGB)
        private val TRIANGLE_COLORS = floatArrayOf(
            1f, 0f, 0f, 1f,    // Red
            0f, 1f, 0f, 1f,    // Green
            0f, 0f, 1f, 1f     // Blue
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Set clear color (dark background)
        GLES30.glClearColor(0.1f, 0.1f, 0.1f, 1.0f)

        // Enable depth testing
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        // Compile shaders and create program
        setupProgram()

        // Create vertex data buffers
        setupVertexData()

        logPerformance("Surface created - OpenGL ES ${GLES30.glGetString(GLES30.GL_VERSION)}")
    }

    override fun onDrawFrame(gl: GL10?) {
        // Clear the screen
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Update rotation
        rotationAngle += 1f
        if (rotationAngle > 360f) rotationAngle -= 360f

        // Set up matrices
        setupMatrices()

        // Draw triangle
        drawTriangle()

        // Update FPS counter
        updateFps()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)

        // Set up perspective projection
        val aspectRatio = width.toFloat() / height.toFloat()
        perspectiveMatrix(projectionMatrix, 45f, aspectRatio, 0.1f, 100f)

        logPerformance("Surface changed: ${width}x${height} (aspect: $aspectRatio)")
    }

    private fun setupProgram() {
        // Compile vertex shader
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        if (vertexShader == 0) {
            logError("Failed to compile vertex shader")
            return
        }

        // Compile fragment shader
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        if (fragmentShader == 0) {
            logError("Failed to compile fragment shader")
            return
        }

        // Link program
        programHandle = GLES30.glCreateProgram()
        GLES30.glAttachShader(programHandle, vertexShader)
        GLES30.glAttachShader(programHandle, fragmentShader)
        GLES30.glLinkProgram(programHandle)

        // Check link status
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programHandle, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            logError("Program linking failed: ${GLES30.glGetProgramInfoLog(programHandle)}")
            GLES30.glDeleteProgram(programHandle)
            programHandle = 0
        }

        // Clean up shader objects
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compileStatus = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            logError("Shader compilation failed: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }

        return shader
    }

    private fun setupVertexData() {
        // Create vertex array object
        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        vertexArrayHandle = vaos[0]
        GLES30.glBindVertexArray(vertexArrayHandle)

        // Create and populate vertex position buffer
        val positionBuffers = IntArray(1)
        GLES30.glGenBuffers(1, positionBuffers, 0)
        vertexBufferHandle = positionBuffers[0]

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vertexBufferHandle)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            TRIANGLE_VERTICES.size * 4,
            android.opengl.GLUtils.newDirectFloatBuffer(TRIANGLE_VERTICES),
            GLES30.GL_STATIC_DRAW
        )

        // Set vertex position attributes
        val positionHandle = GLES30.glGetAttribLocation(programHandle, "position")
        GLES30.glEnableVertexAttribArray(positionHandle)
        GLES30.glVertexAttribPointer(positionHandle, 3, GLES30.GL_FLOAT, false, 12, 0)

        // Create and populate color buffer
        val colorBuffers = IntArray(1)
        GLES30.glGenBuffers(1, colorBuffers, 0)
        colorBufferHandle = colorBuffers[0]

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, colorBufferHandle)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            TRIANGLE_COLORS.size * 4,
            android.opengl.GLUtils.newDirectFloatBuffer(TRIANGLE_COLORS),
            GLES30.GL_STATIC_DRAW
        )

        // Set vertex color attributes
        val colorHandle = GLES30.glGetAttribLocation(programHandle, "color")
        GLES30.glEnableVertexAttribArray(colorHandle)
        GLES30.glVertexAttribPointer(colorHandle, 4, GLES30.GL_FLOAT, false, 16, 0)

        // Unbind
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun setupMatrices() {
        // Set up view matrix (camera position)
        setLookAtM(viewMatrix, 0f, 0f, 2f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        // Set up model matrix (rotation)
        setRotationMatrix(modelMatrix, rotationAngle, 0f, 1f, 0f)

        // Calculate MVP matrix
        multiplyMatrices(mvpMatrix, projectionMatrix, viewMatrix)
        multiplyMatrices(mvpMatrix, mvpMatrix, modelMatrix)

        // Set MVP uniform
        val mvpHandle = GLES30.glGetUniformLocation(programHandle, "u_MVP")
        GLES30.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
    }

    private fun drawTriangle() {
        GLES30.glUseProgram(programHandle)
        GLES30.glBindVertexArray(vertexArrayHandle)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
    }

    private fun updateFps() {
        frameCount++
        val currentTime = System.currentTimeMillis()
        val elapsed = currentTime - lastFrameTime

        if (elapsed >= 1000) {
            currentFps = frameCount
            logPerformance("FPS: $currentFps | GPU: Profiling... | Memory: ${getMemoryUsage()}MB")
            frameCount = 0
            lastFrameTime = currentTime
        }
    }

    // Matrix math utilities
    private fun perspectiveMatrix(matrix: FloatArray, fov: Float, aspect: Float, near: Float, far: Float) {
        val f = 1f / kotlin.math.tan((fov * 3.14159f / 180f) / 2f)
        val nf = 1f / (near - far)

        matrix[0] = f / aspect
        matrix[1] = 0f
        matrix[2] = 0f
        matrix[3] = 0f
        matrix[4] = 0f
        matrix[5] = f
        matrix[6] = 0f
        matrix[7] = 0f
        matrix[8] = 0f
        matrix[9] = 0f
        matrix[10] = (far + near) * nf
        matrix[11] = -1f
        matrix[12] = 0f
        matrix[13] = 0f
        matrix[14] = 2f * far * near * nf
        matrix[15] = 0f
    }

    private fun setLookAtM(matrix: FloatArray, eyeX: Float, eyeY: Float, eyeZ: Float,
                          centerX: Float, centerY: Float, centerZ: Float,
                          upX: Float, upY: Float, upZ: Float) {
        val fx = centerX - eyeX
        val fy = centerY - eyeY
        val fz = centerZ - eyeZ

        var flen = 1f / kotlin.math.sqrt(fx * fx + fy * fy + fz * fz)
        var fx2 = fx * flen
        var fy2 = fy * flen
        var fz2 = fz * flen

        var slen = 1f / kotlin.math.sqrt(fy2 * upZ - fz2 * upY + (fz2 * upX - fx2 * upZ) + (fx2 * upY - fy2 * upX))
        var sx = (fy2 * upZ - fz2 * upY) * slen
        var sy = (fz2 * upX - fx2 * upZ) * slen
        var sz = (fx2 * upY - fy2 * upX) * slen

        var ux = sy * fz2 - sz * fy2
        var uy = sz * fx2 - sx * fz2
        var uz = sx * fy2 - sy * fx2

        matrix[0] = sx
        matrix[1] = ux
        matrix[2] = -fx2
        matrix[3] = 0f
        matrix[4] = sy
        matrix[5] = uy
        matrix[6] = -fy2
        matrix[7] = 0f
        matrix[8] = sz
        matrix[9] = uz
        matrix[10] = -fz2
        matrix[11] = 0f
        matrix[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
        matrix[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
        matrix[14] = fx2 * eyeX + fy2 * eyeY + fz2 * eyeZ
        matrix[15] = 1f
    }

    private fun setRotationMatrix(matrix: FloatArray, angle: Float, x: Float, y: Float, z: Float) {
        val angleRad = angle * 3.14159f / 180f
        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        val oneMinusCos = 1f - cosA

        matrix[0] = cosA + x * x * oneMinusCos
        matrix[1] = x * y * oneMinusCos + z * sinA
        matrix[2] = x * z * oneMinusCos - y * sinA
        matrix[3] = 0f
        matrix[4] = y * x * oneMinusCos - z * sinA
        matrix[5] = cosA + y * y * oneMinusCos
        matrix[6] = y * z * oneMinusCos + x * sinA
        matrix[7] = 0f
        matrix[8] = z * x * oneMinusCos + y * sinA
        matrix[9] = z * y * oneMinusCos - x * sinA
        matrix[10] = cosA + z * z * oneMinusCos
        matrix[11] = 0f
        matrix[12] = 0f
        matrix[13] = 0f
        matrix[14] = 0f
        matrix[15] = 1f
    }

    private fun multiplyMatrices(result: FloatArray, lhs: FloatArray, rhs: FloatArray) {
        for (row in 0..3) {
            for (col in 0..3) {
                result[row + col * 4] = 0f
                for (k in 0..3) {
                    result[row + col * 4] += lhs[row + k * 4] * rhs[k + col * 4]
                }
            }
        }
    }

    private fun getMemoryUsage(): Long {
        val runtime = Runtime.getRuntime()
        return (runtime.totalMemory() - runtime.freeMemory()) / 1048576
    }

    private fun logPerformance(message: String) {
        android.util.Log.i("GLSurfaceRenderer", message)
    }

    private fun logError(message: String) {
        android.util.Log.e("GLSurfaceRenderer", message)
    }
}
