package com.cgvsu.render_engine;

import com.cgvsu.scene.TextureData;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.paint.Color;

import java.util.Objects;

public class Texture {
    private final int width;
    private final int height;
    private final int[] pixels; // ARGB, row-major
    private final TextureData source;

    /**
     * Adapter for the image already decoded by SceneFileOperations; no copy or disk access.
     */
    public Texture(TextureData source) {
        this.source = Objects.requireNonNull(source);
        this.width = source.width();
        this.height = source.height();
        this.pixels = null;
    }

    public Texture(String path) {
        this.source = null;
        Image img = new Image(getClass().getResourceAsStream(path));
        this.width = (int) img.getWidth();
        this.height = (int) img.getHeight();
        this.pixels = new int[width * height];

        PixelReader reader = img.getPixelReader();

        reader.getPixels(
                0, 0, width, height,
                javafx.scene.image.PixelFormat.getIntArgbInstance(),
                pixels, 0, width);
    }

    public int sampleBilinear(double u, double v) {
        if (!Double.isFinite(u) || !Double.isFinite(v))
            throw new IllegalArgumentException("UV coordinates must be finite.");
        u = Math.clamp(u, 0, 1);
        v = Math.clamp(v, 0, 1);
        double x = u * (width - 1);
        double y = v * (height - 1);

        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = Math.min(x0 + 1, width - 1);
        int y1 = Math.min(y0 + 1, height - 1);
        double fx = x - x0;
        double fy = y - y0;

        int c00 = getPixel(x0, y0);
        int c10 = getPixel(x1, y0);
        int c01 = getPixel(x0, y1);
        int c11 = getPixel(x1, y1);

        return lerpARGB(c00, c10, c01, c11, fx, fy);
    }

    private static int lerpARGB(int c00, int c10, int c01, int c11,
                                double fx, double fy) {
        int a = lerpChannel(c00 >>> 24, c10 >>> 24, c01 >>> 24, c11 >>> 24, fx, fy);
        int r = lerpChannel((c00 >> 16) & 0xFF, (c10 >> 16) & 0xFF,
                (c01 >> 16) & 0xFF, (c11 >> 16) & 0xFF, fx, fy);
        int g = lerpChannel((c00 >> 8) & 0xFF, (c10 >> 8) & 0xFF,
                (c01 >> 8) & 0xFF, (c11 >> 8) & 0xFF, fx, fy);
        int b = lerpChannel(c00 & 0xFF, c10 & 0xFF, c01 & 0xFF, c11 & 0xFF, fx, fy);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerpChannel(int a, int b, int c, int d,
                                   double fx, double fy) {
        double top = a + (b - a) * fx;
        double bottom = c + (d - c) * fx;
        return (int) Math.round(top + (bottom - top) * fy);
    }

    public int getPixel(int x, int y) {
        Objects.checkIndex(x, width);
        Objects.checkIndex(y, height);
        return source == null ? pixels[y * width + x] : source.argb(x, y);
    }

    /**
     * OBJ V increases upwards; images start at the top. Out-of-range UVs are clamped.
     */
    public int sampleObjUv(double u, double v) {
        return sampleBilinear(u, 1 - v);
    }

    public static int alpha(int argb) {
        return (argb >>> 24) & 0xFF;
    }

    public static int red(int argb) {
        return (argb >>> 16) & 0xFF;
    }

    public static int green(int argb) {
        return (argb >>> 8) & 0xFF;
    }

    public static int blue(int argb) {
        return argb & 0xFF;
    }

    public static Color getColor(int argb) {
        return Color.rgb(red(argb), green(argb), blue(argb));
    }
}
