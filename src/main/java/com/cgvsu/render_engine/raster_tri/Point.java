package com.cgvsu.render_engine.raster_tri;

import javafx.scene.paint.Color;

public record Point(int x, int y, float z, Color color) {
    @SuppressWarnings("SuspiciousNameCombination")
    public Point transposed() {
        return new Point(y, x, z, color);
    }
}
