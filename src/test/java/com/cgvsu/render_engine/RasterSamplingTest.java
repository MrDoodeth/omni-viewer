package com.cgvsu.render_engine;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.BarycentricCoords;
import com.cgvsu.render_engine.raster_tri.Raster;
import com.cgvsu.render_engine.raster_tri.RasterVertex;
import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.TextureData;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RasterSamplingTest {
    private static double[][] depth(int width, int height) {
        double[][] result = new double[width][height];
        for (var column : result) Arrays.fill(column, Double.POSITIVE_INFINITY);
        return result;
    }

    @Test
    void adjacentBandsHaveNoHorizontalOrDiagonalGapsInEitherWinding() {
        for (boolean reverse : new boolean[]{false, true}) {
            var image = new WritableImage(16, 12);
            var depth = depth(16, 12);
            var raster = new Raster();
            for (double[] band : new double[][]{{1.2, 4.2}, {4.2, 8.2}}) {
                var a = new Vector3f(2.2, band[0], 0);
                var b = new Vector3f(12.2, band[0], 0);
                var c = new Vector3f(12.2, band[1], 0);
                var d = new Vector3f(2.2, band[1], 0);
                raster.drawSolidTriangle(image.getPixelWriter(), depth, a, reverse ? c : b, reverse ? b : c, 0xffffff);
                raster.drawSolidTriangle(image.getPixelWriter(), depth, a, reverse ? d : c, reverse ? c : d, 0xffffff);
            }
            for (int y = 2; y < 8; y++) {
                for (int x = 3; x < 12; x++) {
                    assertEquals(0xffffffff, image.getPixelReader().getArgb(x, y), "Gap at " + x + ", " + y);
                    assertEquals(0, depth[x][y]);
                }
            }
        }
    }

    @Test
    void trianglesAtAndBeyondBufferEdgesStayWithinBounds() {
        for (double offset : new double[]{0, -4}) {
            var image = new WritableImage(8, 8);
            var depth = depth(8, 8);
            var raster = new Raster();
            var a = new Vector3f(offset, offset, 0);
            var b = new Vector3f(12, offset, 0);
            var c = new Vector3f(12, 12, 0);
            var d = new Vector3f(offset, 12, 0);
            assertDoesNotThrow(() -> {
                raster.drawSolidTriangle(image.getPixelWriter(), depth, a, b, c, 0xffffff);
                raster.drawSolidTriangle(image.getPixelWriter(), depth, a, c, d, 0xffffff);
            });
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 8; x++) assertEquals(0xffffffff, image.getPixelReader().getArgb(x, y));
        }
    }

    @Test
    void barycentricsAllowOutsideSamplesAndRetainDoubleCoordinates() {
        var a = new Vector3f(0, 0, 0);
        var b = new Vector3f(8, 0, 0);
        var c = new Vector3f(0, 8, 0);
        var outside = assertDoesNotThrow(() -> BarycentricCoords.of(-1, -1, a, b, c));
        assertTrue(outside.beta() < 0);
        assertTrue(outside.gamma() < 0);
        var vertex = new RasterVertex(1.234567890123, 2.345678901234, .123456789012, 1, a, a, null);
        assertEquals(vertex.x(), vertex.getCoords().x);
        assertEquals(vertex.y(), vertex.getCoords().y);
        assertEquals(vertex.z(), vertex.getCoords().z);
    }

    @Test
    void pixelCentreKeepsDepthAffineAndUvPerspectiveCorrect() {
        var zero = Vector3f.zero();
        var normal = new Vector3f(0, 0, 1);
        var a = new RasterVertex(0, 0, -.8, 1, zero, normal, new Vector2f(0, 0));
        var b = new RasterVertex(8, 0, .2, .25, zero, normal, new Vector2f(1, 0));
        var c = new RasterVertex(0, 8, .8, .5, zero, normal, new Vector2f(0, 1));
        var texture = new Texture(new TextureData(Path.of("not-read.png"), 2, 2,
                new int[]{0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff}));
        var image = new WritableImage(8, 8);
        var depth = depth(8, 8);
        new Raster().drawTriangle(image.getPixelWriter(), depth, a, b, c,
                new RenderSettings(false, true, false, 0), texture, List.of());
        double denominator = .625 + .1875 * .25 + .1875 * .5;
        assertEquals(texture.sampleObjUv(.1875 * .25 / denominator, .1875 * .5 / denominator),
                image.getPixelReader().getArgb(1, 1));
        assertEquals(-.3125, depth[1][1], 1e-12);
    }
}
