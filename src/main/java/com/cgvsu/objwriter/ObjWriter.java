package com.cgvsu.objwriter;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.model.ObjSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

/** Adapted from Task3/cg-task3: geometry-only OBJ writer, preserving original polygons.
 * Materials, groups and other directives not represented in Model cannot be exported.
 */
public final class ObjWriter {
    private static final char LINE_SEPARATOR = '\n';
    private static final int MAX_PRECISION = 100;

    private ObjWriter() {
    }

    /** Uses Float.toString for lossless float round trips, including tiny coordinates. */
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

    /** Fixed decimal precision, retained from the Task 3 API. May intentionally lose detail. */
    public static String write(Model model, int precision) {
        if (precision < 0) throw new ObjWriterException("Precision must not be negative.");
        if (precision > MAX_PRECISION) throw new ObjWriterException("Precision must not exceed " + MAX_PRECISION + ".");
        return serialize(model, precision);
    }

    /** Serialize and validate before touching the destination; replace via a sibling temporary file. */
    public static void writeFile(Path path, Model model) throws IOException {
        String content = write(model);
        Path destination = path.toAbsolutePath().normalize();
        ObjSource source = model.getObjSource();
        if (source != null && source.hasMaterialLibrary()
                && (source.baseDirectory() == null || !source.baseDirectory().equals(destination.getParent()))) {
            throw new ObjWriterException("Cannot safely save an OBJ with material libraries to a different directory; relative resource paths are not rewritten yet.");
        }
        Path temporary = Files.createTempFile(destination.getParent(), ".omni-viewer-", ".obj.tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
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
        appendVector3List(result, "v", model.getVertices(), precision);
        appendVector2List(result, "vt", model.getTextureVertices(), precision);
        appendVector3List(result, "vn", model.getNormals(), precision);
        for (Polygon polygon : model.getPolygons()) {
            result.append('f');
            appendPolygonElements(result, polygon);
            result.append(LINE_SEPARATOR);
        }
        return result.toString();
    }

    private static void appendVector3List(StringBuilder result, String token, List<Vector3f> vectors, Integer precision) {
        for (Vector3f vector : vectors) {
            result.append(token).append(' ')
                    .append(formatFloat(vector.x, precision)).append(' ')
                    .append(formatFloat(vector.y, precision)).append(' ')
                    .append(formatFloat(vector.z, precision)).append(LINE_SEPARATOR);
        }
    }

    private static void appendVector2List(StringBuilder result, String token, List<Vector2f> vectors, Integer precision) {
        for (Vector2f vector : vectors) {
            result.append(token).append(' ')
                    .append(formatFloat(vector.x, precision)).append(' ')
                    .append(formatFloat(vector.y, precision)).append(LINE_SEPARATOR);
        }
    }

    private static void appendPolygonElements(StringBuilder result, Polygon polygon) {
        List<Integer> vertexIndices = polygon.getVertexIndices();
        List<Integer> textureIndices = polygon.getTextureVertexIndices();
        List<Integer> normalIndices = polygon.getNormalIndices();
        boolean hasTextures = !textureIndices.isEmpty();
        boolean hasNormals = !normalIndices.isEmpty();
        for (int index = 0; index < vertexIndices.size(); index++) {
            result.append(' ').append(vertexIndices.get(index) + 1);
            if (hasTextures) {
                result.append('/').append(textureIndices.get(index) + 1);
            } else if (hasNormals) {
                result.append('/');
            }
            if (hasNormals) result.append('/').append(normalIndices.get(index) + 1);
        }
    }

    private static String formatFloat(float value, Integer precision) {
        return precision == null ? Float.toString(value) : String.format(Locale.ROOT, "%." + precision + "f", value);
    }

}
