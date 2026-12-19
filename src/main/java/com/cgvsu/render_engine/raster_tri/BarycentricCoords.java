package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector3f;

public class BarycentricCoords{
    private float alpha;
    private float beta;
    private float gamma;
    public BarycentricCoords(float alpha, float beta, float gamma){
        this.alpha = alpha;
        this.beta = beta;
        this.gamma = gamma;
    }
    public static BarycentricCoords of(float x, float y, Vector3f a, Vector3f b, Vector3f c) {
        float d = doubledArea(a.x, a.y, b.x, b.y, c.x, c.y);
        float d1 = doubledArea(x, y, b.x, b.y, c.x, c.y);
        float d2 = doubledArea(a.x, a.y, x, y, c.x, c.y);
        float d3 = doubledArea(a.x, a.y, b.x, b.y, x, y);
        assert d1 / d >= 0;
        assert d2 / d >= 0;
        assert d3 / d >= 0;
        return new BarycentricCoords(d1 / d, d2 / d, d3 / d);
    }

    private static float doubledArea(float x1, float y1, float x2, float y2, float x3, float y3) {
        return x1 * y2 + x2 * y3 + x3 * y1 - x3 * y2 - x1 * y3 - x2 * y1;
    }
    public void reciprocalWChange(float a, float b, float c){
        alpha= a*alpha;
        beta = b*beta;
        gamma = c*gamma;
    }
    public float alpha(){
        return alpha;
    }
    public float beta(){
        return beta;
    }
    public float gamma(){
        return gamma;
    }
    public float len(){
        return alpha+beta+gamma;
    }
    public void normalize(){
        float len = len();
        alpha/=len;
        beta/=len;
        gamma/=len;
    }
}
