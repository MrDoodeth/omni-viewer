package com.cgvsu.render_engine;

/**
 * CGBook 1.7, pp. 68-69: rgb' = rgb * (1-k + k*l), k=0.5, l=max(0, n dot toLight).
 */
public final class Lighting {
    public static final double DIFFUSE_SHARE = .5;

    private Lighting() {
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
