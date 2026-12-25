package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;

import java.util.List;

public final class Lighting {
    public static final double K = 0.7;
    private Lighting() {
    }

    /**
     * Immutable world-space light used throughout one rendered frame.
     */
    public record Point(Vector3f position, int colorRgb, double intensity) {
    }

    public static int shade(int rgb, Vector3f n, Vector3f p, List<Point> lights) {
        double length = n.length();
        if (length > 0) {
            n = n.divide(length);
        }
        double red = 0, green = red, blue = red;
        for (Point light : lights) {
            Vector3f ray = light.position().subtract(p);
            double distance = ray.length();
            if (distance == 0 || !Double.isFinite(distance)) continue;
            ray = ray.divide(distance);
            double l = light.intensity() * Math.clamp(ray.dot(n), 0, 1);
            red += l * ((light.colorRgb() >> 16) & 255) / 255;
            green += l * ((light.colorRgb() >> 8) & 255) / 255;
            blue += l * (light.colorRgb() & 255) / 255;
        }
        return 0xff000000 | (channel((rgb >> 16) & 255, lightK(red)) << 16)
                | (channel((rgb >> 8) & 255, lightK(green)) << 8) | channel(rgb & 255, lightK(blue));
    }

    private static int channel(int base, double illumination) {
        return (int) Math.round(Math.clamp(base * illumination, 0, 255));
    }
    private static double lightK(double light){
        light = Math.clamp(light, 0, 1);
        return 1-K+K*light;
    }
}
