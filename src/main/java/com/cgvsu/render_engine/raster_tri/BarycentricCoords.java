package com.cgvsu.render_engine.raster_tri;

public record BarycentricCoords(double alpha, double beta, double gamma) {
    public static BarycentricCoords of(double x, double y, Point a, Point b, Point c) {
        return of(x, y, a.x(), a.y(), b.x(), b.y(), c.x(), c.y());
    }

    public static BarycentricCoords of(double x, double y, double ax, double ay, double bx, double by, double cx, double cy) {
        double d = doubledArea(ax, ay, bx, by, cx, cy);
        double d1 = doubledArea(x, y, bx, by, cx, cy);
        double d2 = doubledArea(ax, ay, x, y, cx, cy);
        double d3 = doubledArea(ax, ay, bx, by, x, y);
        return new BarycentricCoords(d1 / d, d2 / d, d3 / d);
    }

    private static double doubledArea(double x1, double y1, double x2, double y2, double x3, double y3) {
        return x1 * y2 + x2 * y3 + x3 * y1 - x3 * y2 - x1 * y3 - x2 * y1;
    }
}
