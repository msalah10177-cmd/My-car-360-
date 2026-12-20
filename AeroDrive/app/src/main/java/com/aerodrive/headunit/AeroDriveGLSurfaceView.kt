package com.aerodrive.headunit

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.AttributeSet

/**
 * Custom GLSurfaceView for AeroDrive
 * Phase 1: Framework setup
 *
 * This view:
 * - Sets up OpenGL ES 3.0 rendering
 * - Configures EGLConfig for optimal performance
 * - Runs rendering in a separate thread
 * - Provides thread-safe access to renderer
 */
class AeroDriveGLSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private lateinit var renderer: GLSurfaceRenderer

    init {
        setupOpenGL()
    }

    private fun setupOpenGL() {
        // Set EGL context client version to 3.0
        setEGLContextClientVersion(3)

        // Create and attach renderer
        renderer = GLSurfaceRenderer()
        setRenderer(renderer)

        // Set render mode to continuous
        // (Change to RENDERMODE_WHEN_DIRTY for battery savings if needed)
        renderMode = RENDERMODE_CONTINUOUSLY

        // Preserve the EGL context when pausing
        preserveEGLContextOnPause = true
    }

    /**
     * Get the current renderer for external control
     */
    fun getGLRenderer(): GLSurfaceRenderer = renderer
}
