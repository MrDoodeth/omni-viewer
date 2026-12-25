package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;

import java.util.List;

public final class Lighting {
    public static final double DIFFUSE_SHARE = .5;

    private Lighting() {
    }

    /**
     * Immutable world-space light used throughout one rendered frame.
     */
    public record Point(Vector3f position, int colorRgb, double intensity) {
    }

    public static int shade(int rgb, Vector3f n, Vector3f p, List<Point> lights) {
        double length = Math.hypot(Math.hypot(n.x, n.y), n.z);
        if (length > 0) {
            n = n.divide(length);
        }
        double red = 1 - DIFFUSE_SHARE, green = red, blue = red;
        for (Point light : lights) {
            double lx = light.position().x - p.x, ly = light.position().y - p.y, lz = light.position().z - p.z;
            double distance = Math.hypot(Math.hypot(lx, ly), lz);
            if (distance == 0 || !Double.isFinite(distance)) continue;
            double diffuse = DIFFUSE_SHARE * light.intensity()
                    * Math.clamp(n.x * (lx / distance) + n.y * (ly / distance) + n.z * (lz / distance), 0, 1);
            red += diffuse * ((light.colorRgb() >> 16) & 255) / 255;
            green += diffuse * ((light.colorRgb() >> 8) & 255) / 255;
            blue += diffuse * (light.colorRgb() & 255) / 255;
        }
        return 0xff000000 | (channel((rgb >> 16) & 255, red) << 16)
                | (channel((rgb >> 8) & 255, green) << 8) | channel(rgb & 255, blue);
    }

    private static int channel(int base, double illumination) {
        return (int) Math.round(Math.clamp(base * illumination, 0, 255));
    }
}
