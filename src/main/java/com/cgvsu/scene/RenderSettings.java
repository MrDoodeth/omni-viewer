package com.cgvsu.scene;

/**
 * Per-scene display preferences. RGB is independent of JavaFX and the math library.
 */
public record RenderSettings(boolean wireframe, boolean texture, boolean lighting, int baseColorRgb) {
    public static final RenderSettings DEFAULT = new RenderSettings(true, false, false, 0x94b8d7);

    public RenderSettings {
        if ((baseColorRgb & 0xff000000) != 0) throw new IllegalArgumentException("Expected a 24-bit RGB color.");
    }
}
