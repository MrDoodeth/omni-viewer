package com.cgvsu.render_engine;

import com.cgvsu.render_engine.raster_tri.Raster;
import com.cgvsu.scene.TextureData;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RasterIntegrationTest {
    private static float[][] depth(int width, int height) {
        float[][] result = new float[width][height];
        for (var column : result) Arrays.fill(column, Float.POSITIVE_INFINITY);
        return result;
    }

    private static void triangle(Raster raster, WritableImage image, float[][] depth, float z, int color) {
        raster.drawSolidTriangle(image.getPixelWriter(), depth, new Vector3f(0, 0, z), new Vector3f(7, 0, z), new Vector3f(0, 7, z), color);
    }

    @Test
    void solidFillWritesDepthInEitherDrawOrder() {
        var raster = new Raster();
        for (boolean nearFirst : new boolean[]{false, true}) {
            var image = new WritableImage(8, 8);
            var depth = depth(8, 8);
            if (nearFirst) {
                triangle(raster, image, depth, -.5f, 0xff0000);
                triangle(raster, image, depth, .5f, 0x0000ff);
            } else {
                triangle(raster, image, depth, .5f, 0x0000ff);
                triangle(raster, image, depth, -.5f, 0xff0000);
            }
            assertEquals(0xffff0000, image.getPixelReader().getArgb(1, 1));
            assertEquals(-.5f, depth[1][1]);
            assertEquals(0, image.getPixelReader().getArgb(7, 7));
        }
    }

    @Test
    void degenerateNonFiniteAndDepthClippedTrianglesWriteNothing() {
        var raster = new Raster();
        var image = new WritableImage(8, 8);
        var depth = depth(8, 8);
        triangle(raster, image, depth, 2, 0xffffff);
        triangle(raster, image, depth, -2, 0xffffff);
        raster.drawSolidTriangle(image.getPixelWriter(), depth, new Vector3f(1, 1, 0), new Vector3f(2, 2, 0), new Vector3f(3, 3, 0), 0xffffff);
        raster.drawSolidTriangle(image.getPixelWriter(), depth, new Vector3f(Float.NaN, 1, 0), new Vector3f(2, 2, 0), new Vector3f(3, 3, 0), 0xffffff);
        assertEquals(0, image.getPixelReader().getArgb(1, 1));
        assertEquals(Float.POSITIVE_INFINITY, depth[1][1]);
    }

    @Test
    void offscreenTrianglesAreBoundedByViewportBeforeRasterLoops() {
        var image = new WritableImage(8, 4);
        var depth = depth(8, 4);
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> new Raster().drawSolidTriangle(image.getPixelWriter(), depth,
                new Vector3f(-1e30f, -1e30f, 0), new Vector3f(1e30f, -1e30f, 0), new Vector3f(0, 1e30f, 0), 0x123456));
        assertEquals(0xff123456, image.getPixelReader().getArgb(2, 2));
    }

    @Test
    void textureAdapterUsesLoadedImageWithCorrectVAndClampedCoordinates() {
        var data = new TextureData(Path.of("not-read-from-disk.png"), 2, 2,
                new int[]{0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff});
        var sampler = new Texture(data);
        assertEquals(0xffff0000, sampler.sampleObjUv(0, 1));
        assertEquals(0xff0000ff, sampler.sampleObjUv(0, 0));
        assertEquals(0xff00ff00, sampler.sampleObjUv(2, 2));
        assertEquals(0xff808080, sampler.sampleObjUv(.5, .5));
        assertThrows(IllegalArgumentException.class, () -> sampler.sampleObjUv(Double.NaN, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> sampler.getPixel(-1, 0));
    }

    @Test
    void splitTriangleCopiesDoNotShareMutableAttributeLists() {
        var original = new PolyData(new ArrayList<>(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0))));
        original.setPointsTextures(new ArrayList<>(List.of(new Vector2f(0, 0), new Vector2f(1, 0), new Vector2f(0, 1))));
        original.setNormals(new ArrayList<>(List.of(new Vector3f(0, 0, 1), new Vector3f(0, 0, 1), new Vector3f(0, 0, 1))));
        original.setColors(new ArrayList<>(List.of(Color.RED, Color.RED, Color.RED)));
        original.setPointsABC(new ArrayList<>(List.of(new Vector3f(2, 0, 0), new Vector3f(3, 0, 0), new Vector3f(2, 1, 0))));
        original.setReciprocalW(List.of(1.0, .5, .25));
        original.setMode(7);
        var first = original.copy();
        var second = original.copy();
        first.swapPoint(new Vector3f(9, 9, 9), new Vector2f(9, 9), new Vector3f(9, 9, 9), Color.BLUE, 0);
        first.swapOrder(0, 1);
        first.swapPoint(Vector3f.zero(), Vector2f.zero(), Vector3f.zero(), Color.BLUE, new Vector3f(99, 0, 0), 0);
        assertEquals(new Vector3f(0, 0, 0), second.getPoint(0));
        assertEquals(new Vector3f(0, 0, 0), original.getPoint(0));
        assertEquals(new Vector3f(0, 0, 1), original.getNormal(0));
        assertEquals(new Vector3f(3, 0, 0), original.getPointABC(1));
        assertEquals(new Vector3f(2, 0, 0), second.getPointABC(0));
        assertEquals(7, second.getMode());
        assertEquals(.5, second.vertex(1).reciprocalW());
    }
}
