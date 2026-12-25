package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector3f;

public class BarycentricCoords{
    private double alpha;
    private double beta;
    private double gamma;
    public BarycentricCoords(double alpha, double beta, double gamma){
        this.alpha = alpha;
        this.beta = beta;
        this.gamma = gamma;
    }
    public static BarycentricCoords of(double x, double y, Vector3f a, Vector3f b, Vector3f c) {
        double d = doubledArea(a.x, a.y, b.x, b.y, c.x, c.y);
        double d1 = doubledArea(x, y, b.x, b.y, c.x, c.y);
        double d2 = doubledArea(a.x, a.y, x, y, c.x, c.y);
        double d3 = doubledArea(a.x, a.y, b.x, b.y, x, y);
        // Negative weights are valid for outside samples; the rasterizer rejects them
        // with a tolerance instead of failing when assertions are enabled.
        return new BarycentricCoords(d1 / d, d2 / d, d3 / d);
    }

    private static double doubledArea(double x1, double y1, double x2, double y2, double x3, double y3) {
        return x1 * y2 + x2 * y3 + x3 * y1 - x3 * y2 - x1 * y3 - x2 * y1;
    }
    public void reciprocalWChange(double a, double b, double c){
        alpha= a*alpha;
        beta = b*beta;
        gamma = c*gamma;
    }
    public double alpha(){
        return alpha;
    }
    public double beta(){
        return beta;
    }
    public double gamma(){
        return gamma;
    }
    public double len(){
        return alpha+beta+gamma;
    }
    public void normalize(){
        double len = len();
        alpha/=len;
        beta/=len;
        gamma/=len;
    }
}
