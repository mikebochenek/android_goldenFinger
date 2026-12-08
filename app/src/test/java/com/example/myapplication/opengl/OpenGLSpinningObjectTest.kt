package com.example.myapplication.opengl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OpenGLSpinningObjectTest {

    @Test
    fun testGLShapeValues() {
        val shapes = GLShape.entries
        assertEquals(6, shapes.size)
        assertEquals(GLShape.CUBE, shapes[0])
        assertEquals("Cube", shapes[0].label)
        assertEquals(GLShape.PYRAMID, shapes[1])
        assertEquals("Pyramid", shapes[1].label)
        assertEquals(GLShape.DIAMOND, shapes[2])
        assertEquals("Diamond", shapes[2].label)
        assertEquals(GLShape.TORUS_KNOT, shapes[3])
        assertEquals("Torus Knot", shapes[3].label)
        assertEquals(GLShape.SPHERE, shapes[4])
        assertEquals("Sphere", shapes[4].label)
        assertEquals(GLShape.TEAPOT, shapes[5])
        assertEquals("Teapot", shapes[5].label)
    }

    @Test
    fun testRendererInitialStateAndControls() {
        val renderer = SpinningObjectRenderer()
        assertEquals(GLShape.CUBE, renderer.currentShape)
        assertFalse(renderer.isPaused)
        assertEquals(1.0f, renderer.speedMultiplier, 0.001f)

        renderer.currentShape = GLShape.TORUS_KNOT
        renderer.isPaused = true
        renderer.speedMultiplier = 2.0f

        assertEquals(GLShape.TORUS_KNOT, renderer.currentShape)
        assertEquals(true, renderer.isPaused)
        assertEquals(2.0f, renderer.speedMultiplier, 0.001f)

        renderer.resetRotation()
        assertEquals(GLShape.TORUS_KNOT, renderer.currentShape)
    }

    @Test
    fun testSpeedMultiplierCyclingAndFormatting() {
        var speed = 1.0f
        assertEquals("1x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(1.5f, speed, 0.001f)
        assertEquals("1.5x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(2.0f, speed, 0.001f)
        assertEquals("2x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(3.0f, speed, 0.001f)
        assertEquals("3x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(5.0f, speed, 0.001f)
        assertEquals("5x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(0.25f, speed, 0.001f)
        assertEquals("0.25x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(0.5f, speed, 0.001f)
        assertEquals("0.5x", formatSpeed(speed))

        speed = getNextSpeedMultiplier(speed)
        assertEquals(1.0f, speed, 0.001f)
    }
}
