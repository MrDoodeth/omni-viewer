package com.cgvsu.model;

import com.cgvsu.math.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Area-weighted smooth normals for rendering, independent of any normals in the OBJ.
 */
public final class NormalCalc {
    private NormalCalc() {
    }

    public static List<Vector3f> calculateVertexNormals(Model model) {
        return calculateVertexNormals(model.getVertices(), model.getPolygons());
    }

    public static List<Vector3f> calculateVertexNormals(List<Vector3f> vertices, List<Polygon> polygons) {
        double[][] sums = new double[vertices.size()][3];
        for (Polygon polygon : polygons) {
            var indices = polygon.getVertexIndices();
            double x = 0, y = 0, z = 0;
            // Newell's method handles n-gons without normalizing degenerate edges or faces.
            for (int i = 0; i < indices.size(); i++) {
                var a = vertices.get(indices.get(i));
                var b = vertices.get(indices.get((i + 1) % indices.size()));
                x += ((double) a.y - b.y) * ((double) a.z + b.z);
                y += ((double) a.z - b.z) * ((double) a.x + b.x);
                z += ((double) a.x - b.x) * ((double) a.y + b.y);
            }
            for (int index : indices) {
                sums[index][0] += x;
                sums[index][1] += y;
                sums[index][2] += z;
            }
        }
        List<Vector3f> result = new ArrayList<>(vertices.size());
        for (double[] sum : sums) {
            double length = Math.sqrt(sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2]);
            result.add(length == 0 ? new Vector3f(0, 0, 0)
                    : new Vector3f((float) (sum[0] / length), (float) (sum[1] / length), (float) (sum[2] / length)));
        }
        return List.copyOf(result);
    }
}
