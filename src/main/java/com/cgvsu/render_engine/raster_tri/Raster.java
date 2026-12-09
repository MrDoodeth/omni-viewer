package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.Lighting;
import com.cgvsu.render_engine.PolyData;
import com.cgvsu.render_engine.Texture;
import com.cgvsu.scene.RenderSettings;
import javafx.scene.image.PixelWriter;

import javax.vecmath.Point3f;

/**
 * CPU scanline rasterization with barycentric depth and perspective-correct attributes.
 */
public class Raster {
    private static final Vector3f ZERO = new Vector3f(0, 0, 0);

    public void drawSolidTriangle(PixelWriter writer, float[][] depth, Point3f a, Point3f b, Point3f c, int rgb) {
        drawTriangle(writer, depth, solid(a), solid(b), solid(c), new RenderSettings(false, false, false, rgb), null, ZERO);
    }

    private static RasterVertex solid(Point3f p) {
        return new RasterVertex(p.x, p.y, p.z, 1, ZERO, ZERO, null);
    }

    public void drawTriangle(PixelWriter writer, float[][] depth, RasterVertex a, RasterVertex b, RasterVertex c,
                             RenderSettings settings, Texture texture, Vector3f light) {
        if (depth.length == 0 || depth[0].length == 0 || !finite(a) || !finite(b) || !finite(c)) return;
        double area = (b.x() - a.x()) * (c.y() - a.y()) - (b.y() - a.y()) * (c.x() - a.x());
        if (area == 0 || !Double.isFinite(area)) return;
        boolean textured = settings.texture() && texture != null && a.uv() != null && b.uv() != null && c.uv() != null;
        int firstY = Math.max(0, (int) Math.ceil(Math.min(a.y(), Math.min(b.y(), c.y())) - .5));
        int lastY = Math.min(depth[0].length - 1, (int) Math.floor(Math.max(a.y(), Math.max(b.y(), c.y())) - .5));
        RasterVertex[] vertices = {a, b, c};
        for (int y = firstY; y <= lastY; y++) {
            double sampleY = y + .5, left = Double.POSITIVE_INFINITY, right = Double.NEGATIVE_INFINITY;
            for (int edge = 0; edge < 3; edge++) {
                var start = vertices[edge];
                var end = vertices[(edge + 1) % 3];
                if (start.y() == end.y() || sampleY < Math.min(start.y(), end.y()) || sampleY >= Math.max(start.y(), end.y()))
                    continue;
                double t = (sampleY - start.y()) / (end.y() - start.y());
                double x = start.x() * (1 - t) + end.x() * t;
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
            if (!Double.isFinite(left) || !Double.isFinite(right)) continue;
            int firstX = Math.max(0, (int) Math.ceil(left - .5));
            int lastX = Math.min(depth.length - 1, (int) Math.floor(right - .5));
            for (int x = firstX; x <= lastX; x++) {
                double beta = ((x + .5 - a.x()) * (c.y() - a.y()) - (y + .5 - a.y()) * (c.x() - a.x())) / area;
                double gamma = ((b.x() - a.x()) * (y + .5 - a.y()) - (b.y() - a.y()) * (x + .5 - a.x())) / area;
                double alpha = 1 - beta - gamma;
                if (alpha < -1e-10 || beta < -1e-10 || gamma < -1e-10) continue;
                // NDC depth is affine in screen space, unlike UV, normals and world positions.
                float z = (float) (alpha * a.z() + beta * b.z() + gamma * c.z());
                if (!Float.isFinite(z) || z < -1 || z > 1 || z >= depth[x][y]) continue;
                double wa = alpha * a.reciprocalW(), wb = beta * b.reciprocalW(), wc = gamma * c.reciprocalW();
                double denominator = wa + wb + wc;
                if (!Double.isFinite(denominator) || denominator <= 0) continue;
                wa /= denominator;
                wb /= denominator;
                wc /= denominator;
                int color = settings.baseColorRgb();
                if (textured) color = texture.sampleObjUv(wa * a.uv().x + wb * b.uv().x + wc * c.uv().x,
                        wa * a.uv().y + wb * b.uv().y + wc * c.uv().y);
                if (settings.lighting()) {
                    double nx = wa * a.normal().x + wb * b.normal().x + wc * c.normal().x;
                    double ny = wa * a.normal().y + wb * b.normal().y + wc * c.normal().y;
                    double nz = wa * a.normal().z + wb * b.normal().z + wc * c.normal().z;
                    double px = wa * a.position().x + wb * b.position().x + wc * c.position().x;
                    double py = wa * a.position().y + wb * b.position().y + wc * c.position().y;
                    double pz = wa * a.position().z + wb * b.position().z + wc * c.position().z;
                    color = Lighting.shade(color, nx, ny, nz, light.x - px, light.y - py, light.z - pz);
                }
                writer.setArgb(x, y, 0xff000000 | color); // The assignment uses opaque RGB, not alpha blending.
                depth[x][y] = z;
            }
        }
    }

    private static boolean finite(RasterVertex p) {
        return p != null && Double.isFinite(p.x()) && Double.isFinite(p.y()) && Double.isFinite(p.z())
                && Double.isFinite(p.reciprocalW()) && p.reciprocalW() > 0 && finite(p.position()) && finite(p.normal())
                && (p.uv() == null || Float.isFinite(p.uv().x) && Float.isFinite(p.uv().y));
    }

    private static boolean finite(Vector3f p) {
        return p != null && Float.isFinite(p.x) && Float.isFinite(p.y) && Float.isFinite(p.z);
    }

    /**
     * Compatibility entry point for the participant's triangle data; the application supplies RenderSettings directly.
     */
    public void drawTriangle(PixelWriter writer, float[][] depth, PolyData data, Vector3f sun) {
        int mode = data.getMode();
        var color = data.getColor(0);
        int rgb = ((int) Math.round(color.getRed() * 255) << 16) | ((int) Math.round(color.getGreen() * 255) << 8)
                | (int) Math.round(color.getBlue() * 255);
        drawTriangle(writer, depth, data.vertex(0), data.vertex(1), data.vertex(2),
                new RenderSettings((mode & 1) != 0, (mode & 2) != 0, (mode & 4) != 0, rgb), data.getTexture(), sun);
    }
}
