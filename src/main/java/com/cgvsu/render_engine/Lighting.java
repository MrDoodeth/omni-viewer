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

    public static int shade(int rgb, double nx, double ny, double nz,
                            double px, double py, double pz, List<Point> lights) {
        double length = Math.hypot(Math.hypot(nx, ny), nz);
        if (length > 0) {
            nx /= length;
            ny /= length;
            nz /= length;
        }
        double red = 1 - DIFFUSE_SHARE, green = red, blue = red;
        for (Point light : lights) {
            double lx = light.position().x - px, ly = light.position().y - py, lz = light.position().z - pz;
            double distance = Math.hypot(Math.hypot(lx, ly), lz);
            if (distance == 0 || !Double.isFinite(distance)) continue;
            double diffuse = DIFFUSE_SHARE * light.intensity()
                    * Math.clamp(nx * (lx / distance) + ny * (ly / distance) + nz * (lz / distance), 0, 1);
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

    public static int shade(int rgb, double nx, double ny, double nz, double lx, double ly, double lz) {
        double normalLength = Math.hypot(Math.hypot(nx, ny), nz);
        double lightLength = Math.hypot(Math.hypot(lx, ly), lz);
        double diffuse = 0;
        if (normalLength > 0 && lightLength > 0 && Double.isFinite(normalLength) && Double.isFinite(lightLength))
            diffuse = Math.clamp((nx / normalLength) * (lx / lightLength)
                    + (ny / normalLength) * (ly / lightLength) + (nz / normalLength) * (lz / lightLength), 0, 1);
        double brightness = 1 - DIFFUSE_SHARE + DIFFUSE_SHARE * diffuse;
        return 0xff000000 | ((int) Math.round(((rgb >> 16) & 255) * brightness) << 16)
                | ((int) Math.round(((rgb >> 8) & 255) * brightness) << 8) | (int) Math.round((rgb & 255) * brightness);
    }
}
