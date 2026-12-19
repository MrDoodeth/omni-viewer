package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;

public final class Lighting {
    public static final double DIFFUSE_SHARE = .5f;

    private Lighting() {
    }

    public static int shade(int rgb, Vector3f n, Vector3f l) {
        double normalLength = (double) Math.hypot(Math.hypot(n.x, n.y), n.z);
        double lightLength = (double) Math.hypot(Math.hypot(l.x, l.y), l.z);
        double diffuse = 0;
        if (normalLength > 0 && lightLength > 0 && Double.isFinite(normalLength) && Double.isFinite(lightLength))
            diffuse = Math.clamp((n.x / normalLength) * (l.x / lightLength)
                    + (n.y / normalLength) * (l.y / lightLength) + (n.z / normalLength) * (l.z / lightLength), 0, 1);
        double brightness = 1 - DIFFUSE_SHARE + DIFFUSE_SHARE * diffuse;
        return 0xff000000 | ( (int)Math.round(((rgb >> 16) & 255) * brightness) << 16)
                | ( (int)Math.round(((rgb >> 8) & 255) * brightness) << 8) |  (int)Math.round((rgb & 255) * brightness);
    }
}
