package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.Raster;
import com.cgvsu.render_engine.raster_tri.RasterVertex;
import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.TextureData;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ShadingTest {
    private static final Vector3f ZERO = new Vector3f(0, 0, 0);
    private static final Vector3f NORMAL = new Vector3f(0, 0, 1);

    private static double[][] depth() {
        double[][] result = new double[8][8];
        for (var column : result) Arrays.fill(column, Double.POSITIVE_INFINITY);
        return result;
    }

    @Test
    void bookLightingNormalizesDirectionsAndKeepsAmbientLight() {
        assertEquals(0xff804020, Lighting.shade(0x804020, 0, 0, 5, 0, 0, 20));
        assertEquals(0xff402010, Lighting.shade(0x804020, 0, 0, 5, 0, 0, -20));
        assertEquals(0xff402010, Lighting.shade(0x804020, 0, 0, 5, 20, 0, 0));
        assertEquals(0xff808080, Lighting.shade(0xffffff, 0, 0, 0, 0, 0, 20));
        assertEquals(0xff808080, Lighting.shade(0xffffff, 0, 0, 1, 0, 0, 0));
    }

    @Test
    void coloredLightsMixPerChannelAndSaturateWithoutOverflow() {
        var position = new Vector3f(0, 0, 5);
        var red = new Lighting.Point(position, 0xff0000, 1);
        var blue = new Lighting.Point(position, 0x0000ff, 1);
        assertEquals(0xffff8080, Lighting.shade(0xffffff, 0, 0, 1, 0, 0, 0, List.of(red)));
        assertEquals(0xffff80ff, Lighting.shade(0xffffff, 0, 0, 1, 0, 0, 0, List.of(red, blue)));
        assertEquals(0xffff80ff, Lighting.shade(0xffffff, 0, 0, 1, 0, 0, 0, List.of(blue, red)));
        assertEquals(0xffffffff, Lighting.shade(0xffffff, 0, 0, 1, 0, 0, 0,
                List.of(new Lighting.Point(position, 0xffffff, 10))));
    }

    @Test
    void noLightsOrZeroIntensityKeepsOnlyAmbientAndDoesNotTintBase() {
        assertEquals(0xff402010, Lighting.shade(0x804020, 0, 0, 1, 0, 0, 0, List.of()));
        assertEquals(0xff402010, Lighting.shade(0x804020, 0, 0, 1, 0, 0, 0,
                List.of(new Lighting.Point(new Vector3f(0, 0, 5), 0xff0000, 0))));
        assertEquals(0xff808080, Lighting.shade(0xffffff, 0, 0, 0, 0, 0, 0,
                List.of(new Lighting.Point(new Vector3f(0, 0, 5), 0xff0000, 1))));
    }

    @Test
    void coloredLightingIsAppliedToTextureOnlyWhenLightingEnabled() {
        var a = new RasterVertex(0, 0, 0, 1, ZERO, NORMAL, new Vector2f(1, 0));
        var b = new RasterVertex(8, 0, 0, 1, ZERO, NORMAL, new Vector2f(1, 0));
        var c = new RasterVertex(0, 8, 0, 1, ZERO, NORMAL, new Vector2f(1, 0));
        var lights = List.of(new Lighting.Point(new Vector3f(0, 0, 5), 0xff0000, 1));
        for (boolean lit : new boolean[]{false, true}) {
            var image = new WritableImage(8, 8);
            new Raster().drawTriangle(image.getPixelWriter(), depth(), a, b, c,
                    new RenderSettings(false, true, lit, 0), texture(), lights);
            assertEquals(lit ? 0xffff8080 : 0xffffffff, image.getPixelReader().getArgb(1, 1));
        }
    }

    @Test
    void normalMatrixHandlesNonUniformMirroredAndSingularScaleWithoutTranslation() {
        Matrix4f matrix = scaledTranslated(2);
        var result = new NormalTransform(matrix).apply(new Vector3f(1, 1, 0));
        assertEquals(1 / Math.sqrt(5), result.x, 1e-6);
        assertEquals(2 / Math.sqrt(5), result.y, 1e-6);
        matrix = scaledTranslated(-2);
        result = new NormalTransform(matrix).apply(new Vector3f(1, 1, 0));
        assertEquals(-1 / Math.sqrt(5), result.x, 1e-6);
        assertEquals(2 / Math.sqrt(5), result.y, 1e-6);
        matrix = scaledTranslated(0);
        assertEquals(ZERO, new NormalTransform(matrix).apply(NORMAL));
    }

    @Test
    void normalMatrixRotatesAndAvoidsFloatDeterminantOverflowAndUnderflow() {
        Matrix4f matrix = GraphicConveyor.rotateScaleTranslate(new Vector3f(1, 1, 1),
                new Vector3f(0, (float) (Math.PI / 2), 0), ZERO);
        var rotated = new NormalTransform(matrix).apply(NORMAL);
        assertEquals(1, rotated.x, 1e-6);
        assertEquals(0, rotated.z, 1e-6);
        for (float scale : new float[]{1e-20f, 1e20f}) {
            matrix = GraphicConveyor.rotateScaleTranslate(new Vector3f(scale, scale, scale), ZERO, ZERO);
            assertEquals(NORMAL, new NormalTransform(matrix).apply(NORMAL));
        }
    }

    private static Matrix4f scaledTranslated(float xScale) {
        return GraphicConveyor.rotateScaleTranslate(new Vector3f(xScale, 1, 1), ZERO, new Vector3f(100, 0, 0));
    }

    @Test
    void perspectiveCorrectUvKeepsNdcDepthAffine() {
        Texture texture = texture();
        var a = new RasterVertex(0, 0, -.8, 1, ZERO, NORMAL, new Vector2f(0, 0));
        var b = new RasterVertex(8, 0, .2, .25, new Vector3f(8, 0, 0), NORMAL, new Vector2f(1, 0));
        var c = new RasterVertex(0, 8, .8, .5, new Vector3f(0, 8, 0), NORMAL, new Vector2f(0, 1));
        var image = new WritableImage(8, 8);
        var depth = depth();
        new Raster().drawTriangle(image.getPixelWriter(), depth, a, b, c,
                new RenderSettings(false, true, false, 0), texture, new Vector3f(0, 0, 5));
        double alpha = .625, beta = .1875, gamma = .1875;
        double denominator = alpha + beta * .25 + gamma * .5;
        int expected = texture.sampleObjUv(beta * .25 / denominator, gamma * .5 / denominator);
        assertEquals(expected, image.getPixelReader().getArgb(1, 1));
        assertNotEquals(texture.sampleObjUv(beta, gamma), image.getPixelReader().getArgb(1, 1));
        assertEquals(-.3125f, depth[1][1], 1e-6);
    }

    @Test
    void textureAndLightAreIndependentAndComposeWithPerspectiveWorldPositions() {
        var a = new RasterVertex(0, 0, 0, 1, ZERO, NORMAL, new Vector2f(0, 0));
        var b = new RasterVertex(8, 0, 0, .25, new Vector3f(8, 0, 0), NORMAL, new Vector2f(1, 0));
        var c = new RasterVertex(0, 8, 0, .5, new Vector3f(0, 8, 0), NORMAL, new Vector2f(0, 1));
        var light = new Vector3f(0, 0, 5);
        double denominator = .625 + .1875 * .25 + .1875 * .5;
        double wb = .1875 * .25 / denominator, wc = .1875 * .5 / denominator;
        for (boolean textured : new boolean[]{false, true}) {
            for (boolean lit : new boolean[]{false, true}) {
                var image = new WritableImage(8, 8);
                var settings = new RenderSettings(false, textured, lit, 0xabcdef);
                new Raster().drawTriangle(image.getPixelWriter(), depth(), a, b, c, settings, texture(), light);
                int expected = textured ? texture().sampleObjUv(wb, wc) : 0xffabcdef;
                if (lit) expected = Lighting.shade(expected, 0, 0, 1, -8 * wb, -8 * wc, 5);
                assertEquals(expected, image.getPixelReader().getArgb(1, 1));
            }
        }
    }

    @Test
    void missingTextureOrUvFallsBackToBaseColorAndStillWritesDepth() {
        var a = new RasterVertex(0, 0, 0, 1, ZERO, NORMAL, null);
        var b = new RasterVertex(8, 0, 0, 1, ZERO, NORMAL, new Vector2f(0, 0));
        var c = new RasterVertex(0, 8, 0, 1, ZERO, NORMAL, new Vector2f(0, 0));
        for (Texture texture : new Texture[]{null, texture()}) {
            var image = new WritableImage(8, 8);
            var depth = depth();
            new Raster().drawTriangle(image.getPixelWriter(), depth, a, b, c,
                    new RenderSettings(false, true, false, 0x123456), texture, ZERO);
            assertEquals(0xff123456, image.getPixelReader().getArgb(1, 1));
            assertEquals(0, depth[1][1]);
        }
    }

    @Test
    void scanlineHandlesFlatEdgesWindingAndVertexPermutations() {
        var raster = new Raster();
        var vertices = new RasterVertex[]{new RasterVertex(0, 0, 0, 1, ZERO, ZERO, null),
                new RasterVertex(8, 0, 0, 1, ZERO, ZERO, null), new RasterVertex(0, 8, 0, 1, ZERO, ZERO, null)};
        for (int[] permutation : new int[][]{{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}}) {
            var image = new WritableImage(8, 8);
            raster.drawTriangle(image.getPixelWriter(), depth(), vertices[permutation[0]], vertices[permutation[1]], vertices[permutation[2]],
                    RenderSettings.DEFAULT, null, ZERO);
            assertEquals(0xff000000 | RenderSettings.DEFAULT.baseColorRgb(), image.getPixelReader().getArgb(1, 1));
            assertEquals(0, image.getPixelReader().getArgb(7, 7));
        }
    }

    private static Texture texture() {
        return new Texture(new TextureData(Path.of("not-read.png"), 2, 2,
                new int[]{0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff}));
    }
}
