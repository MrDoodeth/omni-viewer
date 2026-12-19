package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.Lighting;
import com.cgvsu.render_engine.Texture;
import com.cgvsu.scene.RenderSettings;
import javafx.scene.image.PixelWriter;
import javafx.scene.paint.Color;


/**
 * CPU scanline rasterization with barycentric depth and perspective-correct attributes.
 */
public class Raster {
    private static final Vector3f ZERO = new Vector3f(0, 0, 0);

    public void drawSolidTriangle(PixelWriter writer, float[][] depth, Vector3f a, Vector3f b, Vector3f c, int rgb) {
        drawTriangle(writer, depth, solid(a), solid(b), solid(c), new RenderSettings(false, false, false, rgb), null, ZERO);
    }

    private static RasterVertex solid(Vector3f p) {
        return new RasterVertex(p.x, p.y, p.z, 1, ZERO, ZERO, null);
    }

    public void drawTriangle(PixelWriter writer, float[][] depth, RasterVertex a, RasterVertex b, RasterVertex c,
                             RenderSettings settings, Texture texture, Vector3f light) {
        if (depth.length == 0 || depth[0].length == 0 || !finite(a) || !finite(b) || !finite(c)) return;
        float area = (b.x() - a.x()) * (c.y() - a.y()) - (b.y() - a.y()) * (c.x() - a.x());
        if (area == 0 || !Float.isFinite(area)) return;

        boolean textured = settings.texture() && texture != null && a.uv() != null && b.uv() != null && c.uv() != null;
        int firstY = Math.max(0, (int) Math.ceil(Math.min(a.y(), Math.min(b.y(), c.y())) - .5));
        int lastY = Math.min(depth[0].length - 1, (int) Math.floor(Math.max(a.y(), Math.max(b.y(), c.y())) - .5));
        RasterVertex[] vertices = {a, b, c};
        for (int y = firstY-2; y <= lastY+2; y++) {
            float sampleY = (float) (y + .5), left = Float.POSITIVE_INFINITY, right = Float.NEGATIVE_INFINITY;
            for (int edge = 0; edge < 3; edge++) {
                RasterVertex start = vertices[edge];
                RasterVertex end = vertices[(edge + 1) % 3];
                if (start.y() == end.y() || sampleY < Math.min(start.y(), end.y()) || sampleY >= Math.max(start.y(), end.y()))
                    continue;
                float t = (sampleY - start.y()) / (end.y() - start.y());
                float x = start.x() * (1 - t) + end.x() * t;
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
            if (!Float.isFinite(left) || !Float.isFinite(right)) continue;
            int firstX = Math.max(0, (int) Math.ceil(left - .5));
            int lastX = Math.min(depth.length - 1, (int) Math.floor(right - .5));
            for (int x = firstX-2; x <= lastX+2; x++) {
                BarycentricCoords bc = BarycentricCoords.of(x, y, a.getCoords(), b.getCoords(), c.getCoords());
                if (bc.alpha() < -1e-10 || bc.beta() < -1e-10 || bc.gamma() < -1e-10) continue;
                float z = interpolate(bc, a.z(), b.z(), c.z());
                if (!Float.isFinite(z) || z < -1 || z > 1 || z > depth[x][y]) continue;
                bc.reciprocalWChange(a.reciprocalW(), b.reciprocalW(), c.reciprocalW());
                float len = bc.len();
                if (!Float.isFinite(len) || len <= 0) continue;
                bc.normalize();
                int color = settings.baseColorRgb();
                if (textured) {
                    Vector2f dot = interpolatePoints2(a.uv(), b.uv(), c.uv(), bc);
                    color = texture.sampleObjUv(dot.x, dot.y);
                }
                if (settings.lighting()) {
                    Vector3f norm = interpolatePoints3(a.normal(), b.normal(), c.normal(), bc);
                    Vector3f pos = interpolatePoints3(a.position(), b.position(), c.position(), bc);
                    light = light.subtract(pos);
                    color = Lighting.shade(color, norm, light);
                }
                writer.setArgb(x, y, 0xff000000 | color); // The assignment uses opaque RGB, not alpha blending.
                depth[x][y] = z;
            }
        }
    }

    private static boolean finite(RasterVertex p) {
        return p != null && Float.isFinite(p.x()) && Float.isFinite(p.y()) && Float.isFinite(p.z())
                && Float.isFinite(p.reciprocalW()) && p.reciprocalW() > 0 && finite(p.position()) && finite(p.normal())
                && (p.uv() == null || Float.isFinite(p.uv().x) && Float.isFinite(p.uv().y));
    }

    private static boolean finite(Vector3f p) {
        return p != null && Float.isFinite(p.x) && Float.isFinite(p.y) && Float.isFinite(p.z);
    }

    /**
     * Draws a line using Bresenham's algorithm, taking the Z-buffer into account.
     * Employs an adaptive depth bias to eliminate Z-fighting artifacts.
     */
    public static void drawLineBresenham(PixelWriter pw, float[][] depth,
                                         RasterVertex a, RasterVertex b, int color) {
        int x0 = Math.round(a.x());
        int y0 = Math.round(a.y());
        int x1 = Math.round(b.x());
        int y1 = Math.round(b.y());

        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;

        int steps = Math.max(dx, dy);
        if (steps == 0) return;

        float z0 = a.z();
        float z1 = b.z();

        float dzTotal = Math.abs(z1 - z0);

        int step = 0;
        while (true) {
            float t = (float) step / steps;
            float z = z0 + (z1 - z0) * t;

            if (x0 >= 0 && x0 < depth.length && y0 >= 0 && y0 < depth[0].length) {
                float currentDepth = depth[x0][y0];

                float tolerance = 1e-4f;

                float stepDz = (steps > 0) ? (dzTotal / steps) : 0;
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
    private float interpolate(BarycentricCoords bc, float a1, float a2, float a3){
        return (bc.alpha()*a1+bc.beta()*a2+bc.gamma()*a3);
    }
    private Vector2f interpolatePoints2(Vector2f a, Vector2f b, Vector2f c, BarycentricCoords bc){
        int x = (int) (bc.alpha()*a.x+ bc.beta()*b.x+bc.gamma()*c.x);
        int y = (int) (bc.alpha()*a.y+ bc.beta()*b.y+bc.gamma()*c.y);
        return new Vector2f(x, y);
    }
    private Vector3f interpolatePoints3(Vector3f a, Vector3f b, Vector3f c, BarycentricCoords bc){
        float x =  (bc.alpha()*a.x+ bc.beta()*b.x+bc.gamma()*c.x);
        float y =  (bc.alpha()*a.y+ bc.beta()*b.y+bc.gamma()*c.y);
        float z = (bc.alpha()*a.z+ bc.beta()*b.z+bc.gamma()*c.z);
        return new Vector3f(x, y, z);
    }
    private Color mulColByNum(Color color, float num){
        return Color.rgb((int) (color.getRed()*num*255), (int) (color.getGreen()*num*255), (int) (color.getBlue()*num*255));
    }

    private float linearInterpolate(float x1, float x2, float t) {
        return x1 + (x2 - x1) * Math.clamp(t, 0, 1);
    }

    private Color colorInterpolate(Color c1, Color c2, float t) {
        return Color.rgb(
                (int) (linearInterpolate((float) c1.getRed(), (float) c2.getRed(), t) * 255),
                (int) (linearInterpolate((float) c1.getGreen(), (float) c2.getGreen(), t) * 255),
                (int) (linearInterpolate((float) c1.getBlue(), (float) c2.getBlue(), t) * 255)
        );
    }

    private Color colorBaryInterpolate(Color c1, Color c2, Color c3, BarycentricCoords bc) {
        return Color.rgb(
                (int) ((c1.getRed() * bc.alpha() + c2.getRed() * bc.beta()
                        + c3.getRed() * bc.gamma()) * 255),
                (int) ((c1.getGreen() * bc.alpha() + c2.getGreen() * bc.beta()
                        + c3.getGreen() * bc.gamma()) * 255),
                (int) ((c1.getBlue() * bc.alpha() + c2.getBlue() * bc.beta()
                        + c3.getBlue() * bc.gamma()) * 255)
        );
    }

    private Color withOpacity(Color color, float opacity) {
        return Color.rgb(
                (int) (color.getRed() * 255),
                (int) (color.getGreen() * 255),
                (int) (color.getBlue() * 255),
                opacity
        );
    }
}
