package com.cgvsu.render_engine;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.Raster;
import com.cgvsu.render_engine.raster_tri.RasterVertex;
import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.TextureData;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;

import com.cgvsu.math.Matrix4f;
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
    void missingTextureOrUvFallsBackToBaseColorAndStillWritesDepth() {
        var a = new RasterVertex(0, 0, 0, 1, ZERO, NORMAL, null);
        var b = new RasterVertex(8, 0, 0, 1, ZERO, NORMAL, new Vector2f(0, 0));
        var c = new RasterVertex(0, 8, 0, 1, ZERO, NORMAL, new Vector2f(0, 0));
        for (Texture texture : new Texture[]{null, texture()}) {
            var image = new WritableImage(8, 8);
            var depth = depth();
            new Raster().drawTriangle(image.getPixelWriter(), depth, a, b, c,
                    new RenderSettings(false, true, false, 0x123456), texture, List.of());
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
                    RenderSettings.DEFAULT, null, List.of());
            assertEquals(0xff000000 | RenderSettings.DEFAULT.baseColorRgb(), image.getPixelReader().getArgb(1, 1));
            assertEquals(0, image.getPixelReader().getArgb(7, 7));
        }
    }

    private static Texture texture() {
        return new Texture(new TextureData(Path.of("not-read.png"), 2, 2,
                new int[]{0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff}));
    }
}
