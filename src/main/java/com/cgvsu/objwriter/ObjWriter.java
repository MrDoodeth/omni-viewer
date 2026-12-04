package com.cgvsu.objwriter;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.ObjSource;
import com.cgvsu.model.Polygon;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

/**
 * Adapted from Task3/cg-task3. Unchanged imported OBJ text is preserved; generated
 * models use geometry-only export. See README for the restrictions after editing.
 */
public final class ObjWriter {
    private static final char LINE_SEPARATOR = '\n';
    private static final int MAX_PRECISION = 100;

    private ObjWriter() {
    }

    /**
     * Preserves unchanged source text; otherwise serializes generated geometry without rounding.
     */
    public static String write(Model model) {
        if (model == null) throw new ObjWriterException("Model must not be null.");
        ObjSource source = model.getObjSource();
        if (source != null) {
            if (!model.isObjSourceCurrent()) {
                throw new ObjWriterException("The imported OBJ was modified. Its original records cannot yet be safely reconciled with edited geometry.");
            }
            return source.text();
        }
        return serialize(model, null);
    }

    /**
     * Fixed decimal precision, retained from the Task 3 API. May intentionally lose detail.
     */
    public static String write(Model model, int precision) {
        if (precision < 0) throw new ObjWriterException("Precision must not be negative.");
        if (precision > MAX_PRECISION) throw new ObjWriterException("Precision must not exceed " + MAX_PRECISION + ".");
        return serialize(model, precision);
    }

    /**
     * Validate first; stream to a sibling temporary file before replacing the destination.
     */
    public static void writeFile(Path path, Model model) throws IOException {
        validateSource(model);
        Path destination = path.toAbsolutePath().normalize();
        ObjSource source = model.getObjSource();
        if (source != null && source.hasMaterialLibrary()
                && (source.baseDirectory() == null || !source.baseDirectory().equals(destination.getParent()))) {
            throw new ObjWriterException("Cannot safely save an OBJ with material libraries to a different directory; relative resource paths are not rewritten yet.");
        }
        Path temporary = Files.createTempFile(destination.getParent(), ".omni-viewer-", ".obj.tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                ObjSource original = model.getObjSource();
                if (original != null) writer.write(original.text());
                else writeGeometry(writer, model, null);
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String serialize(Model model, Integer precision) {
        if (model == null) throw new ObjWriterException("Model must not be null.");
        StringBuilder result = new StringBuilder();
        try {
            writeGeometry(result, model, precision);
        } catch (IOException impossible) {
            throw new java.io.UncheckedIOException(impossible);
        }
        return result.toString();
    }

    private static void validateSource(Model model) {
        if (model == null) throw new ObjWriterException("Model must not be null.");
        if (model.getObjSource() != null && !model.isObjSourceCurrent()) {
            throw new ObjWriterException("The imported OBJ was modified. Its original records cannot yet be safely reconciled with edited geometry.");
        }
    }

    private static void writeGeometry(Appendable result, Model model, Integer precision) throws IOException {
        appendVector3List(result, "v", model.getVertices(), precision);
        appendVector2List(result, "vt", model.getTextureVertices(), precision);
        appendVector3List(result, "vn", model.getNormals(), precision);
        for (Polygon polygon : model.getPolygons()) {
            result.append('f');
            appendPolygonElements(result, polygon);
            result.append(LINE_SEPARATOR);
        }
    }

    private static void appendVector3List(Appendable result, String token, List<Vector3f> vectors, Integer precision) throws IOException {
        for (Vector3f vector : vectors) {
            result.append(token).append(' ')
                    .append(formatFloat(vector.x, precision)).append(' ')
                    .append(formatFloat(vector.y, precision)).append(' ')
                    .append(formatFloat(vector.z, precision)).append(LINE_SEPARATOR);
        }
    }

    private static void appendVector2List(Appendable result, String token, List<Vector2f> vectors, Integer precision) throws IOException {
        for (Vector2f vector : vectors) {
            result.append(token).append(' ')
                    .append(formatFloat(vector.x, precision)).append(' ')
                    .append(formatFloat(vector.y, precision)).append(LINE_SEPARATOR);
        }
    }

    private static void appendPolygonElements(Appendable result, Polygon polygon) throws IOException {
        List<Integer> vertexIndices = polygon.getVertexIndices();
        List<Integer> textureIndices = polygon.getTextureVertexIndices();
        List<Integer> normalIndices = polygon.getNormalIndices();
        boolean hasTextures = !textureIndices.isEmpty();
        boolean hasNormals = !normalIndices.isEmpty();
        for (int index = 0; index < vertexIndices.size(); index++) {
            result.append(' ').append(Integer.toString(vertexIndices.get(index) + 1));
            if (hasTextures) {
                result.append('/').append(Integer.toString(textureIndices.get(index) + 1));
            } else if (hasNormals) {
                result.append('/');
            }
            if (hasNormals) result.append('/').append(Integer.toString(normalIndices.get(index) + 1));
        }
    }

    private static String formatFloat(float value, Integer precision) {
        return precision == null ? Float.toString(value) : String.format(Locale.ROOT, "%." + precision + "f", value);
    }

}
