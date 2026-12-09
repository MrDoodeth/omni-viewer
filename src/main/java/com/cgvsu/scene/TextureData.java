package com.cgvsu.scene;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Immutable top-to-bottom, row-major ARGB pixels; no JavaFX objects or per-frame decoding.
 */
public final class TextureData {
    private final Path path;
    private final int width;
    private final int height;
    private final int[] pixels;

    public TextureData(Path path, int width, int height, int[] pixels) {
        this.path = Objects.requireNonNull(path).toAbsolutePath().normalize();
        if (width <= 0 || height <= 0 || (long) width * height != pixels.length)
            throw new IllegalArgumentException("Invalid texture dimensions.");
        this.width = width;
        this.height = height;
        this.pixels = pixels.clone();
    }

    public Path path() {
        return path;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int argb(int x, int y) {
        Objects.checkIndex(x, width);
        Objects.checkIndex(y, height);
        return pixels[y * width + x];
    }
}
