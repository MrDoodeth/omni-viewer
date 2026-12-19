package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;

/**
 * Screen coordinates retain NDC depth and reciprocal clip W; other attributes are world-space.
 */
public record RasterVertex(double x, double y, double z, double reciprocalW,
                           Vector3f position, Vector3f normal, Vector2f uv) {
    public Vector3f getCoords(){
        return new Vector3f((float) x, (float) y, (float) z);
    }
}
