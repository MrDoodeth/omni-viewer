package com.cgvsu.render_engine.raster_tri;

import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.PolyData;
import com.cgvsu.render_engine.Texture;
import javafx.scene.image.PixelWriter;
import javafx.scene.paint.Color;

import javax.vecmath.Point2f;
import javax.vecmath.Point3f;
import java.util.List;

public class Raster {
    /**
     * Verified UI path. Experimental texture/lighting code below is deliberately not advertised yet.
     */
    public void drawSolidTriangle(PixelWriter writer, float[][] depth, Point3f a, Point3f b, Point3f c, int rgb) {
        if (depth.length == 0 || depth[0].length == 0 || !finite(a) || !finite(b) || !finite(c)) return;
        double area = ((double) b.x - a.x) * ((double) c.y - a.y) - ((double) b.y - a.y) * ((double) c.x - a.x);
        if (area == 0 || !Double.isFinite(area)) return;
        int minX = Math.max(0, (int) Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
        int maxX = Math.min(depth.length - 1, (int) Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
        int minY = Math.max(0, (int) Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
        int maxY = Math.min(depth[0].length - 1, (int) Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                var bc = BarycentricCoords.of(x + .5, y + .5, a.x, a.y, b.x, b.y, c.x, c.y);
                if (bc.alpha() < -1e-10 || bc.beta() < -1e-10 || bc.gamma() < -1e-10) continue;
                float z = (float) (bc.alpha() * a.z + bc.beta() * b.z + bc.gamma() * c.z);
                if (!Float.isFinite(z) || z < -1 || z > 1 || z >= depth[x][y]) continue;
                writer.setArgb(x, y, 0xff000000 | rgb);
                depth[x][y] = z;
            }
        }
    }

    private static boolean finite(Point3f point) {
        return Float.isFinite(point.x) && Float.isFinite(point.y) && Float.isFinite(point.z);
    }

    private float darkCoef;

    private double linearInterpolate(double x1, double x2, double t) {
        return x1 + (x2 - x1) * Math.clamp(t, 0, 1);
    }

    private Color colorInterpolate(Color c1, Color c2, double t) {
        return Color.rgb(
                (int) (linearInterpolate(c1.getRed(), c2.getRed(), t) * 255),
                (int) (linearInterpolate(c1.getGreen(), c2.getGreen(), t) * 255),
                (int) (linearInterpolate(c1.getBlue(), c2.getBlue(), t) * 255)
        );
    }

    private Color colorBaryInterpolate(Color c1, Color c2, Color c3, BarycentricCoords bc) {
        return Color.rgb(
                (int) ((c1.getRed() * bc.alpha() + c2.getRed() * bc.beta()
                        + c3.getRed() * bc.gamma()) * 255),
                (int) ((c1.getGreen() * bc.alpha() + c2.getGreen() * bc.beta()
                        + c3.getGreen() * bc.gamma()) * 255),
                (int) ((c1.getBlue() * bc.alpha() + c2.getBlue() * bc.beta()
                        + c3.getBlue() * bc.gamma()) * 255)
        );
    }


    private void drawLine(PixelWriter pw, Point start, Point end, float[][] z_buffer) {
        boolean steep = Math.abs(end.y() - start.y()) > Math.abs(end.x() - start.x());
        if (steep) {
            start = start.transposed();
            end = end.transposed();
        }

        if (end.x() < start.x()) {
            Point t = start;
            start = end;
            end = t;
        }

        int dx = end.x() - start.x();
        int dy = end.y() - start.y();
        double grad = (double) dy / dx;

        double intersectY = start.y() + grad;

        double alpha = 0;
        double da = 1.0 / dx;
        for (int x = start.x(); x <= end.x(); x++) {
            alpha += da;
            int y = (int) Math.floor(intersectY);
            double f = intersectY - y;
            //Color color = colorInterpolate(start.color(), end.color(), alpha);
            Color color = Color.BLACK;
            float z = (float) linearInterpolate(start.z(), end.z(), alpha);
            intersectY += grad;
            int x1 = x, y1 = y;
            if (steep) {
                int t = x1;
                x1 = y1;
                y1 = t;
            }
            if (x >= z_buffer.length || y >= z_buffer[0].length || x < 0 || y < 0 || z < -1 || z > 1) {
                continue;
            }
            if (z_buffer[x1][y1] >= z) {
                plot(pw, false, x1, y1, color);
                plot(pw, false, x1, y1 + 1, color);
                z_buffer[x1][y1] = z;
            }

        }
    }

    private void plot(PixelWriter pw, boolean steep, int x, int y, Color color) {
        pw.setColor(steep ? y : x, steep ? x : y, color);
    }

    /**
     * Experimental legacy shading path; not used by RenderEngine until UV/light-space fixes are finished.
     */
    @Deprecated
    public void drawTriangle(PixelWriter pw, float[][] z_buffer, PolyData polyData, Vector3f sun) {
        Point3f a1 = polyData.getPoints().get(0);
        Point3f b1 = polyData.getPoints().get(1);
        Point3f c1 = polyData.getPoints().get(2);

        Color col1 = polyData.getColors().get(0);
        Color col2 = polyData.getColors().get(1);
        Color col3 = polyData.getColors().get(2);

        Point a = new Point((int) a1.x, (int) a1.y, a1.z, col1);
        Point b = new Point((int) b1.x, (int) b1.y, b1.z, col2);
        Point c = new Point((int) c1.x, (int) c1.y, c1.z, col3);

        if (b.y() < a.y()) {
            Point t = a;
            a = b;
            b = t;
            polyData.swapOrder(0, 1);
        }
        if (c.y() < b.y()) {
            Point t = b;
            b = c;
            c = t;
            polyData.swapOrder(1, 2);
        }
        if (b.y() < a.y()) {
            Point t = a;
            a = b;
            b = t;
            polyData.swapOrder(0, 1);
        }

        double t = (double) (b.y() - a.y()) / (c.y() - a.y());


        Point d = new Point((int) Math.round(linearInterpolate(a.x(), c.x(), t)), b.y(), (float) linearInterpolate(a.z(), c.z(), t),
                colorInterpolate(a.color(), c.color(), t));

        Point3f dPoint = new Point3f(d.x(), d.y(), d.z());

        Point2f dTexture = new Point2f((float) linearInterpolate(polyData.getPointTexture(0).x, polyData.getPointTexture(2).x, t),
                (float) linearInterpolate(polyData.getPointTexture(0).y, polyData.getPointTexture(2).y, t));

        Point3f dNormal = new Point3f((float) linearInterpolate(polyData.getNormal(0).x, polyData.getNormal(2).x, t),
                (float) linearInterpolate(polyData.getNormal(0).y, polyData.getNormal(2).y, t),
                (float) linearInterpolate(polyData.getNormal(0).z, polyData.getNormal(2).z, t));


        Color dColor = colorInterpolate(polyData.getColor(0), polyData.getColor(2), t);

        PolyData polyData1 = polyData.copy();

        polyData1.swapPoint(dPoint, dTexture, dNormal, dColor, 2);
        PolyData polyData2 = polyData.copy();
        polyData2.swapPoint(dPoint, dTexture, dNormal, dColor, 0);
        polyData2.swapOrder(0, 2);
        polyData2.swapOrder(0, 1);

        drawLine(pw, a, b, z_buffer);
        drawLine(pw, b, c, z_buffer);
        drawLine(pw, c, a, z_buffer);

        drawSimpleTriangle(pw, a, b, d, z_buffer, polyData1, sun);
        drawSimpleTriangle(pw, b, c, d, z_buffer, polyData2, sun);

    }

    private void drawSimpleTriangle(PixelWriter pw, Point a, Point b, Point c, float[][] z_buffer, PolyData polyData, Vector3f sun) {
        double p = 0;
        double t;
        darkCoef = 0.5f;

        for (int y = a.y() + 1; y <= b.y(); y++) {
            p += 1.0 / (b.y() - a.y());
            double left = linearInterpolate(a.x(), b.x(), p);
            double right = linearInterpolate(
                    b.y() == c.y() ? a.x() : c.x(),
                    b.y() == c.y() ? c.x() : b.x(), p);
            if (right < left) {
                t = left;
                left = right;
                right = t;
            }
            for (int x = (int) Math.ceil(left); x <= (int) Math.floor(right); x++) {
                BarycentricCoords bc = BarycentricCoords.of(x, y, a, b, c);
                float z = interpolate(bc, a.z(), b.z(), c.z());
                if (x >= z_buffer.length || y >= z_buffer[0].length || x < 0 || y < 0 || z < -1 || z > 1) {
                    continue;
                }
                if (z_buffer[x][y] > z) {
                    if (polyData.getPointsTextures() != null) {
                        Texture texture = polyData.getTexture();

                        Point2f point2f = interpolatePoints2(polyData.getPointTexture(0), polyData.getPointTexture(1), polyData.getPointTexture(2), bc);
                        //System.out.println(point2f.x+" "+point2f.y);
                        int pixel = texture.getPixel((int) point2f.x, (int) point2f.y);
                        Color color = Texture.getColor(pixel);

                        List<Point3f> normals = polyData.getNormals();
                        Point3f interpolatedNormal = interpolatePoints3(normals.get(0), normals.get(1), normals.get(2), bc);
                        Vector3f normal = new Vector3f(interpolatedNormal.x, interpolatedNormal.y, interpolatedNormal.z);
                        Vector3f ray = new com.cgvsu.math.Vector3f(x, y, z).subtract(sun).normalize();
                        normal = normal.multiply(-1);
                        float l = normal.dot(ray);
                        if (l > 1) {
                            System.out.println(l);
                            l = 1;
                            System.out.println(normal);
                            System.out.println(ray);
                        } else if (l < 0) {
                            l = 0;
                        }
                        color = mulColByNum(color, (1 - darkCoef + darkCoef * l));

                        pw.setColor(x, y, color);

                        z_buffer[x][y] = z;
                    } else {
                        pw.setColor(x, y,
                                colorBaryInterpolate(a.color(), b.color(), c.color(), bc));
                    }
                }


            }
        }
    }

    private float interpolate(BarycentricCoords bc, float a1, float a2, float a3) {
        return (float) (bc.alpha() * a1 + bc.beta() * a2 + bc.gamma() * a3);
    }

    private Point2f interpolatePoints2(Point2f a, Point2f b, Point2f c, BarycentricCoords bc) {
//        System.out.println(bc.alpha()+" "+bc.beta()+" "+bc.gamma());
//        System.out.println(a.x+" "+b.x+" "+c.x);
        int x = (int) (bc.alpha() * a.x + bc.beta() * b.x + bc.gamma() * c.x);
        int y = (int) (bc.alpha() * a.y + bc.beta() * b.y + bc.gamma() * c.y);
        return new Point2f(x, y);
    }

    private Point3f interpolatePoints3(Point3f a, Point3f b, Point3f c, BarycentricCoords bc) {
        float x = (float) (bc.alpha() * a.x + bc.beta() * b.x + bc.gamma() * c.x);
        float y = (float) (bc.alpha() * a.y + bc.beta() * b.y + bc.gamma() * c.y);
        float z = (float) (bc.alpha() * a.z + bc.beta() * b.z + bc.gamma() * c.z);
        return new Point3f(x, y, z);
    }

    private Color mulColByNum(Color color, float num) {
        return Color.rgb((int) (color.getRed() * num * 255), (int) (color.getGreen() * num * 255), (int) (color.getBlue() * num * 255));
    }

}
