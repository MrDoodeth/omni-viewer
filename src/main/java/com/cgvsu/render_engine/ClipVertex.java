package com.cgvsu.render_engine;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.RasterVertex;

/**
 * Attributes are interpolated before perspective division when an edge crosses a clip plane.
 */
public record ClipVertex(float x, float y, float z, float w,
                         Vector3f position, Vector3f normal, Vector2f uv) {
    public boolean finite() {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) && Double.isFinite(w)
                && finite(position) && finite(normal)
                && (uv == null || Float.isFinite(uv.x) && Float.isFinite(uv.y));
    }

    private static boolean finite(Vector3f v) {
        return v != null && Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
    }

    public ClipVertex withUv(Vector2f value) {
        return new ClipVertex(x, y, z, w, position, normal, value);
    }

    public ClipVertex interpolate(ClipVertex other, float t) {
        return new ClipVertex(lerp(x, other.x, t), lerp(y, other.y, t), lerp(z, other.z, t), lerp(w, other.w, t),
                lerp(position, other.position, t), lerp(normal, other.normal, t),
                uv == null || other.uv == null ? null : new Vector2f((float) lerp(uv.x, other.uv.x, t),
                        (float) lerp(uv.y, other.uv.y, t)));
    }

    private static float lerp(float a, float b, float t) {
        return a * (1 - t) + b * t;
    }

    private static Vector3f lerp(Vector3f a, Vector3f b, float t) {
        return new Vector3f( lerp(a.x, b.x, t),  lerp(a.y, b.y, t),  lerp(a.z, b.z, t));
    }

    public RasterVertex project(int width, int height) {
        if (!finite() || w <= 0) return null;
        float inverse = 1 / w;
        return new RasterVertex((x * inverse + 1) * (width - 1) / 2,
                (1 - y * inverse) * (height - 1) / 2, z * inverse, inverse, position, normal, uv);
    }
}
