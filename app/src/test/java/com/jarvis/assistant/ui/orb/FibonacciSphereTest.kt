package com.jarvis.assistant.ui.orb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class FibonacciSphereTest {

    @Test
    fun generatesExactly700UnitSpherePointsByDefault() {
        val sphere = FibonacciSphere()
        assertEquals(700, sphere.points.size)

        sphere.points.forEach { point ->
            val length = sqrt(
                point.x * point.x +
                    point.y * point.y +
                    point.z * point.z
            )
            assertTrue("Point must lie on unit sphere: $length", abs(length - 1f) < 0.00001f)
        }
    }

    @Test
    fun explicitPointCountIsRespected() {
        assertEquals(12, FibonacciSphere(12).points.size)
        assertEquals(1, FibonacciSphere(1).points.size)
    }

    @Test
    fun projectionKeepsCenterForOriginAndUsesPerspective() {
        val sphere = FibonacciSphere()
        val projected = sphere.project(
            point = FibonacciSphere.Point3D(0f, 0f, 1f),
            angleY = 0f,
            angleX = 0f,
            radiusPx = 100f,
            centerX = 50f,
            centerY = 75f
        )

        assertEquals(50f, projected.screenX, 0.0001f)
        assertEquals(75f, projected.screenY, 0.0001f)
        assertTrue(projected.perspective > 1f)
        assertTrue(projected.depth > 0f)
    }

    @Test
    fun frontPointsReceiveLargerPerspectiveThanBackPoints() {
        val sphere = FibonacciSphere()
        val front = sphere.project(
            FibonacciSphere.Point3D(0f, 0f, 1f), 0f, 0f, 100f, 0f, 0f
        )
        val back = sphere.project(
            FibonacciSphere.Point3D(0f, 0f, -1f), 0f, 0f, 100f, 0f, 0f
        )

        assertTrue(front.perspective > back.perspective)
        assertTrue(front.depth > back.depth)
    }
}
