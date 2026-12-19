package com.cgvsu.render_engine;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HomogeneousClipperTest {
    private static ClipVertex vertex(float x, float y, float z, float w, float u, float v) {
        return new ClipVertex(x, y, z, w, new Vector3f(u * 2, v * 2, 0), new Vector3f(0, 0, 1), new Vector2f(u, v));
    }

    @Test
    void nearPlaneClipsInsteadOfDiscardingWholeTriangleAndInterpolatesAttributes() {
        var polygon = HomogeneousClipper.triangle(vertex(-.5f, -.5f, 0, 1, 0, 0),
                vertex(.5f, -.5f, 0, 1, 1, 0), vertex(0, .5f, -2, 1, 0, 1));
        assertEquals(4, polygon.size());
        assertTrue(polygon.stream().anyMatch(v -> Math.abs(v.z() + 1) < 1e-9 && v.uv().y == .5f && v.position().y == 1));
        for (var point : polygon) {
            assertTrue(point.finite());
            assertTrue(Math.abs(point.x()) <= point.w() + 1e-9);
            assertTrue(Math.abs(point.y()) <= point.w() + 1e-9);
            assertTrue(Math.abs(point.z()) <= point.w() + 1e-9);
            assertNotNull(point.project(80, 40));
        }
    }

    @Test
    void clippingHandlesAllSixPlanesAndVerticesBehindCamera() {
        for (float[] outside : new float[][]{{-2, 0, 0, 1}, {2, 0, 0, 1}, {0, -2, 0, 1}, {0, 2, 0, 1}, {0, 0, -2, 1}, {0, 0, 2, 1}, {0, .5f, -2, -1}}) {
            var polygon = HomogeneousClipper.triangle(vertex(-.25f, -.25f, 0, 1, 0, 0), vertex(.25f, -.25f, 0, 1, 1, 0),
                    vertex(outside[0], outside[1], outside[2], outside[3], 0, 1));
            assertTrue(polygon.size() >= 3);
            for (var point : polygon) {
                assertTrue(point.finite());
                assertTrue(Math.abs(point.x()) <= point.w() + 1e-9);
                assertTrue(Math.abs(point.y()) <= point.w() + 1e-9);
                assertTrue(Math.abs(point.z()) <= point.w() + 1e-9);
                assertNotNull(point.project(80, 40));
            }
        }
    }

    @Test
    void outsideAndNonFiniteGeometryIsIgnoredAndLinesAreClipped() {
        assertTrue(HomogeneousClipper.triangle(vertex(2, 0, 0, 1, 0, 0), vertex(3, 0, 0, 1, 0, 0), vertex(2, 1, 0, 1, 0, 0)).isEmpty());
        assertTrue(HomogeneousClipper.triangle(vertex(Float.NaN, 0, 0, 1, 0, 0), vertex(0, 0, 0, 1, 0, 0), vertex(0, 1, 0, 1, 0, 0)).isEmpty());
        var segment = HomogeneousClipper.line(vertex(-2, 0, 0, 1, 0, 0), vertex(2, 0, 0, 1, 1, 0));
        assertEquals(2, segment.size());
        assertEquals(0, segment.get(0).project(80, 40).x(), 1e-8);
        assertEquals(79, segment.get(1).project(80, 40).x(), 1e-8);
    }
}
