package com.cgvsu.render_engine;

/**
 * Only advertise a feature when the renderer actually implements it.
 */
public record RenderCapabilities(boolean fill, boolean texture, boolean lighting) {
    public static final RenderCapabilities WIREFRAME_ONLY = new RenderCapabilities(false, false, false);

    public RenderCapabilities {
        if (!fill && (texture || lighting)) throw new IllegalArgumentException("Shading requires polygon fill.");
    }
}
