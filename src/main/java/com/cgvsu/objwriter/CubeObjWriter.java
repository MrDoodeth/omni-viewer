package com.cgvsu.objwriter;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class CubeObjWriter {

    public static void writeCube(Path path, float n, float cx, float cy, float cz)
            throws IOException {

        float h = n * 0.5f;

        float[][] v = {
                {cx - h, cy - h, cz - h}, // 1
                {cx + h, cy - h, cz - h}, // 2
                {cx + h, cy + h, cz - h}, // 3
                {cx - h, cy + h, cz - h}, // 4
                {cx - h, cy - h, cz + h}, // 5
                {cx + h, cy - h, cz + h}, // 6
                {cx + h, cy + h, cz + h}, // 7
                {cx - h, cy + h, cz + h}, // 8
        };

        int[][] faces = {
                {5, 6, 7, 8}, // front  (+Z)
                {2, 1, 4, 3}, // back   (-Z)
                {1, 5, 8, 4}, // left   (-X)
                {6, 2, 3, 7}, // right  (+X)
                {4, 8, 7, 3}, // top    (+Y)
                {1, 2, 6, 5}, // bottom (-Y)
        };

        try (BufferedWriter w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {

            for (float[] p : v) {
                w.write(String.format(Locale.US,"v %.6f %.6f %.6f%n", p[0], p[1], p[2]));
            }
            w.write('\n');

            for (int i = 0; i < v.length; i++) {
                w.write("vt 0.0 0.0\n");
            }
            w.write('\n');

            float[][] normals = {
                    { 0, 0, 1}, // front
                    { 0, 0,-1}, // back
                    {-1, 0, 0}, // left
                    { 1, 0, 0}, // right
                    { 0, 1, 0}, // top
                    { 0,-1, 0}, // bottom
            };
            for (float[] nrm : normals) {
                w.write(String.format(Locale.US,"vn %.6f %.6f %.6f%n", nrm[0], nrm[1], nrm[2]));
            }
            w.write('\n');

            for (int f = 0; f < faces.length; f++) {
                int vnIndex = f + 1;
                StringBuilder sb = new StringBuilder("f ");
                for (int idx : faces[f]) {
                    sb.append(idx).append('/').append(idx)
                            .append('/').append(vnIndex).append(' ');
                }
                w.write(sb.toString().trim());
                w.write('\n');
            }
        }
    }
}