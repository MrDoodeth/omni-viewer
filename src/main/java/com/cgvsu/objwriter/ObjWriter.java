package com.cgvsu.objwriter;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;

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
        Path destination = path.toAbsolutePath();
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
        validate(model);
        StringBuilder result = new StringBuilder();
        appendVector3List(result, "v", model.vertices, precision);
        appendVector2List(result, "vt", model.textureVertices, precision);
        appendVector3List(result, "vn", model.normals, precision);
        for (Polygon polygon : model.polygons) {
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

    private static void validate(Model model) {
        if (model == null) throw new ObjWriterException("Model must not be null.");
        if (model.vertices == null || model.textureVertices == null || model.normals == null || model.polygons == null) {
            throw new ObjWriterException("Model collections must not be null.");
        }
        validateVector3List(model.vertices, "Vertex");
        validateVector3List(model.normals, "Normal");
        for (Vector2f vector : model.textureVertices) {
            if (vector == null || !Float.isFinite(vector.x) || !Float.isFinite(vector.y)) {
                throw new ObjWriterException("Texture coordinates must be finite and non-null.");
            }
        }
        for (int i = 0; i < model.polygons.size(); i++) {
            Polygon polygon = model.polygons.get(i);
            String label = "Face " + (i + 1) + ": ";
            if (polygon == null) throw new ObjWriterException(label + "polygon must not be null.");
            List<Integer> vertices = polygon.getVertexIndices();
            if (vertices == null || vertices.size() < 3) throw new ObjWriterException(label + "at least three vertices required.");
            validateIndices(vertices, model.vertices.size(), vertices.size(), label + "vertex");
            validateIndices(polygon.getTextureVertexIndices(), model.textureVertices.size(), vertices.size(), label + "texture");
            validateIndices(polygon.getNormalIndices(), model.normals.size(), vertices.size(), label + "normal");
        }
    }

    private static void validateVector3List(List<Vector3f> vectors, String kind) {
        for (Vector3f vector : vectors) {
            if (vector == null || !Float.isFinite(vector.x) || !Float.isFinite(vector.y) || !Float.isFinite(vector.z)) {
                throw new ObjWriterException(kind + " coordinates must be finite and non-null.");
            }
        }
    }

    private static void validateIndices(List<Integer> indices, int size, int count, String label) {
        if (indices == null || (!indices.isEmpty() && indices.size() != count)) {
            throw new ObjWriterException(label + " indices must be empty or match the vertex count.");
        }
        for (Integer index : indices) {
            if (index == null || index < 0 || index >= size) throw new ObjWriterException(label + " index out of range.");
        }
    }
}
