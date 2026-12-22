package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.Lighting;
import com.cgvsu.render_engine.Texture;
import com.cgvsu.scene.RenderSettings;
import javafx.scene.image.PixelWriter;

import java.util.List;


/**
 * CPU scanline rasterization with barycentric depth and perspective-correct attributes.
 */
// TODO: see if it's possible to rewrite this
public class Raster {
    private static final Vector3f ZERO = Vector3f.zero();

    public void drawSolidTriangle(PixelWriter writer, double[][] depth, Vector3f a, Vector3f b, Vector3f c, int rgb) {
        drawTriangle(writer, depth, solid(a), solid(b), solid(c), new RenderSettings(false, false, false, rgb), null, ZERO);
    }

    private static RasterVertex solid(Vector3f p) {
        return new RasterVertex(p.x, p.y, p.z, 1, ZERO, ZERO, null);
    }

    public void drawTriangle(PixelWriter writer, double[][] depth, RasterVertex a, RasterVertex b, RasterVertex c,
                             RenderSettings settings, Texture texture, Vector3f light) {
        drawTriangle(writer, depth, a, b, c, settings, texture, List.of(new Lighting.Point(light, 0xffffff, 1)));
    }

    public void drawTriangle(PixelWriter writer, double[][] depth, RasterVertex a, RasterVertex b, RasterVertex c,
                             RenderSettings settings, Texture texture, List<Lighting.Point> lights) {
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
                double z = alpha * a.z() + beta * b.z() + gamma * c.z();
                if (!Double.isFinite(z) || z < -1 || z > 1 || z >= depth[x][y]) continue;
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
                    color = Lighting.shade(color, nx, ny, nz, px, py, pz, lights);
                }
                writer.setArgb(x, y, 0xff000000 | color); // The assignment uses opaque RGB, not alpha blending.
                depth[x][y] = z;
            }
        }
    }

    private static boolean finite(RasterVertex p) {
        return p != null && Vector3f.checkFinite(new Vector3f(p.x(), p.y(), p.z()))
                && Double.isFinite(p.reciprocalW()) && p.reciprocalW() > 0
                && Vector3f.checkFinite(p.position())
                && Vector3f.checkFinite(p.normal())
                && (p.uv() == null || Vector2f.checkFinite(p.uv()));
    }

    /**
     * Draws a line using Bresenham's algorithm, taking the Z-buffer into account.
     * Employs an adaptive depth bias to eliminate Z-fighting artifacts.
     */
    public static void drawLineBresenham(PixelWriter pw, double[][] depth,
                                         RasterVertex a, RasterVertex b, int color) {
        int x0 = (int) Math.round(a.x());
        int y0 = (int) Math.round(a.y());
        int x1 = (int) Math.round(b.x());
        int y1 = (int) Math.round(b.y());

        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;

        int steps = Math.max(dx, dy);
        if (steps == 0) return;

        double z0 = a.z();
        double z1 = b.z();

        double dzTotal = Math.abs(z1 - z0);

        int step = 0;
        while (true) {
            double t = (double) step / steps;
            double z = z0 + (z1 - z0) * t;

            if (x0 >= 0 && x0 < depth.length && y0 >= 0 && y0 < depth[0].length) {
                double currentDepth = depth[x0][y0];

                double tolerance = 1e-4f;

                double stepDz = (steps > 0) ? (dzTotal / steps) : 0;
                tolerance += stepDz * 1.5f;

                tolerance += Math.abs(z) * 1e-5f;

                if (z >= -1.0f && z <= 1.0f && z <= currentDepth + tolerance) {
                    pw.setArgb(x0, y0, 0xff000000 | color);
                    depth[x0][y0] = z - 1e-6f;
                }
            }

            if (x0 == x1 && y0 == y1) break;

            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
            step++;
        }
    }
}
