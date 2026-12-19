package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;

public final class Lighting {
    public static final float DIFFUSE_SHARE = .5f;

    private Lighting() {
    }

    public static int shade(int rgb, Vector3f n, Vector3f l) {
        float normalLength = (float) Math.hypot(Math.hypot(n.x, n.y), n.z);
        float lightLength = (float) Math.hypot(Math.hypot(l.x, l.y), l.z);
        float diffuse = 0;
        if (normalLength > 0 && lightLength > 0 && Double.isFinite(normalLength) && Double.isFinite(lightLength))
            diffuse = Math.clamp((n.x / normalLength) * (l.x / lightLength)
                    + (n.y / normalLength) * (l.y / lightLength) + (n.z / normalLength) * (l.z / lightLength), 0, 1);
        float brightness = 1 - DIFFUSE_SHARE + DIFFUSE_SHARE * diffuse;
        return 0xff000000 | ( Math.round(((rgb >> 16) & 255) * brightness) << 16)
                | ( Math.round(((rgb >> 8) & 255) * brightness) << 8) |  Math.round((rgb & 255) * brightness);
    }
}
