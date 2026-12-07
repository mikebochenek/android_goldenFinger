package com.example.myapplication.opengl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OpenGLSpinningObjectTest {

    @Test
    fun testGLShapeValues() {
        val shapes = GLShape.entries
        assertEquals(3, shapes.size)
        assertEquals(GLShape.CUBE, shapes[0])
        assertEquals("Cube", shapes[0].label)
        assertEquals(GLShape.PYRAMID, shapes[1])
        assertEquals("Pyramid", shapes[1].label)
        assertEquals(GLShape.DIAMOND, shapes[2])
        assertEquals("Diamond", shapes[2].label)
    }

    @Test
    fun testRendererInitialStateAndControls() {
        val renderer = SpinningObjectRenderer()
        assertEquals(GLShape.CUBE, renderer.currentShape)
        assertFalse(renderer.isPaused)
        assertEquals(1.0f, renderer.speedMultiplier, 0.001f)

        renderer.currentShape = GLShape.PYRAMID
        renderer.isPaused = true
        renderer.speedMultiplier = 2.0f

        assertEquals(GLShape.PYRAMID, renderer.currentShape)
        assertEquals(true, renderer.isPaused)
        assertEquals(2.0f, renderer.speedMultiplier, 0.001f)

        renderer.resetRotation()
        assertEquals(GLShape.PYRAMID, renderer.currentShape)
    }
}
