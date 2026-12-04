package com.cgvsu.objreader;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.ObjSource;
import com.cgvsu.model.Polygon;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Reads polygonal OBJ geometry; material, grouping and free-form directives are ignored.
 * Attributes may differ between faces, but must be consistent within each face.
 */
public final class ObjReader {
    private ObjReader() {
    }

    public static Model read(String fileContent) {
        if (fileContent == null) throw new ObjReaderException("File content must not be null.", 0);
        try {
            return readText(fileContent, null);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception); // StringReader does not perform external I/O.
        }
    }

    public static Model readFile(Path path) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        return readText(Files.readString(absolute, StandardCharsets.UTF_8), absolute.getParent());
    }

    /**
     * Does not close the caller's reader. File I/O errors are not treated as syntax errors.
     */
    public static Model readFrom(Reader source) throws IOException {
        if (source == null) throw new ObjReaderException("Reader must not be null.", 0);
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        int count;
        while ((count = source.read(buffer)) != -1) text.append(buffer, 0, count);
        return readText(text.toString(), null);
    }

    private static Model readText(String text, Path baseDirectory) throws IOException {
        Reader source = new StringReader(text);
        BufferedReader reader = source instanceof BufferedReader buffered ? buffered : new BufferedReader(source);
        GeometryDraft result = new GeometryDraft();
        StringBuilder logicalLine = new StringBuilder();
        int lineNumber = 0;
        int startLine = 1;
        boolean continued = false;
        String line;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            if (lineNumber == 1 && line.startsWith("\uFEFF")) line = line.substring(1);
            int comment = line.indexOf('#');
            if (comment >= 0) line = line.substring(0, comment);
            line = line.trim();
            if (!continued) startLine = lineNumber;
            continued = line.endsWith("\\");
            logicalLine.append(continued ? line.substring(0, line.length() - 1) : line).append(' ');
            if (continued) continue;
            parseLine(logicalLine.toString().trim(), startLine, result);
            logicalLine.setLength(0);
        }
        if (continued) throw new ObjReaderException("Unfinished line continuation.", startLine);
        if (result.vertices.isEmpty() || result.faces.isEmpty()) {
            throw new ObjReaderException("Model must contain vertices and faces.", lineNumber);
        }
        // Positive absolute indices may refer to records later in the file.
        List<Polygon> polygons = new ArrayList<>(result.faces.size());
        for (ParsedFace face : result.faces) {
            validateIndices(face.vertices(), result.vertices.size(), "Vertex", face.lineNumber());
            validateIndices(face.textures(), result.textureVertices.size(), "Texture", face.lineNumber());
            validateIndices(face.normals(), result.normals.size(), "Normal", face.lineNumber());
            polygons.add(new Polygon(face.vertices(), face.textures(), face.normals()));
        }
        Model model = new Model(result.vertices, result.textureVertices, result.normals, polygons);
        model.attachObjSource(new ObjSource(text, baseDirectory, result.hasMaterialLibrary, List.copyOf(result.preservedOnlyFeatures)));
        return model;
    }

    private static void parseLine(String line, int lineNumber, GeometryDraft result) {
        if (line.isEmpty()) return;
        List<String> words = new ArrayList<>(Arrays.asList(line.split("\\s+")));
        String token = words.removeFirst();
        switch (token) {
            case "v" -> {
                result.vertices.add(parseVertex(words, lineNumber));
                if (words.size() >= 6) result.preservedOnlyFeatures.add("vertex-color");
                if (words.size() == 4) result.preservedOnlyFeatures.add("vertex-weight");
            }
            case "vt" -> {
                result.textureVertices.add(parseTextureVertex(words, lineNumber));
                if (words.size() == 3) result.preservedOnlyFeatures.add("texture-coordinate-3d");
            }
            case "vn" -> result.normals.add(parseNormal(words, lineNumber));
            case "f" -> {
                ParsedFace face = parseFace(words, lineNumber);
                resolveRelativeIndices(face.vertices(), result.vertices.size(), "Vertex", lineNumber);
                resolveRelativeIndices(face.textures(), result.textureVertices.size(), "Texture", lineNumber);
                resolveRelativeIndices(face.normals(), result.normals.size(), "Normal", lineNumber);
                result.faces.add(face);
            }
            case "mtllib" -> {
                result.hasMaterialLibrary = true;
                result.preservedOnlyFeatures.add(token);
            }
            default -> result.preservedOnlyFeatures.add(token);
        }
    }

    private static void resolveRelativeIndices(List<Integer> indices, int size, String kind, int lineNumber) {
        for (int i = 0; i < indices.size(); i++) {
            int index = indices.get(i);
            if (index >= 0) continue;
            // parseFaceWord subtracts one; undo that offset when resolving a negative OBJ index.
            index = size + index + 1;
            if (index < 0 || index >= size)
                throw new ObjReaderException(kind + " relative index out of range.", lineNumber);
            indices.set(i, index);
        }
    }

    private static void validateIndices(List<Integer> indices, int size, String kind, int lineNumber) {
        for (int index : indices) {
            if (index < 0 || index >= size) throw new ObjReaderException(kind + " index out of range.", lineNumber);
        }
    }

    protected static Vector3f parseVertex(List<String> words, int lineNumber) {
        // Common vertex-color extension: xyz rgb or xyz rgba. Colors are retained in
        // the original OBJ text, but are not currently exposed to the renderer.
        if (words.size() != 3 && words.size() != 4 && words.size() != 6 && words.size() != 7) {
            checkCount(words, 3, 7, "vertex", lineNumber);
            throw new ObjReaderException("Unsupported vertex arguments (expected xyz, xyzw, xyzrgb or xyzrgba).", lineNumber);
        }
        float x = parseFinite(words.get(0), lineNumber);
        float y = parseFinite(words.get(1), lineNumber);
        float z = parseFinite(words.get(2), lineNumber);
        float w = words.size() == 4 ? parseFinite(words.get(3), lineNumber) : 1;
        if (words.size() >= 6) {
            for (int i = 3; i < words.size(); i++) parseFinite(words.get(i), lineNumber);
        }
        if (w == 0) throw new ObjReaderException("Vertex weight must not be zero.", lineNumber);
        x /= w;
        y /= w;
        z /= w;
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
            throw new ObjReaderException("Vertex coordinates overflow after division by weight.", lineNumber);
        }
        return new Vector3f(x, y, z);
    }

    protected static Vector2f parseTextureVertex(List<String> words, int lineNumber) {
        checkCount(words, 1, 3, "texture vertex", lineNumber);
        float u = parseFinite(words.get(0), lineNumber);
        float v = words.size() >= 2 ? parseFinite(words.get(1), lineNumber) : 0;
        // The renderer uses 2D UVs; the third component stays in the original source.
        if (words.size() == 3) parseFinite(words.get(2), lineNumber);
        return new Vector2f(u, v);
    }

    protected static Vector3f parseNormal(List<String> words, int lineNumber) {
        checkCount(words, 3, 3, "normal", lineNumber);
        return new Vector3f(parseFinite(words.get(0), lineNumber),
                parseFinite(words.get(1), lineNumber), parseFinite(words.get(2), lineNumber));
    }

    private static void checkCount(List<String> words, int min, int max, String kind, int lineNumber) {
        if (words.size() < min) throw new ObjReaderException("Too few " + kind + " arguments.", lineNumber);
        if (words.size() > max) throw new ObjReaderException("Too many " + kind + " arguments.", lineNumber);
    }

    private static float parseFinite(String value, int lineNumber) {
        try {
            float number = Float.parseFloat(value);
            if (!Float.isFinite(number)) throw new NumberFormatException();
            return number;
        } catch (NumberFormatException exception) {
            throw new ObjReaderException("Failed to parse float value.", lineNumber);
        }
    }

    private static ParsedFace parseFace(List<String> words, int lineNumber) {
        if (words.size() < 3) throw new ObjReaderException("Face must have at least three vertices.", lineNumber);
        ArrayList<Integer> vertices = new ArrayList<>();
        ArrayList<Integer> textures = new ArrayList<>();
        ArrayList<Integer> normals = new ArrayList<>();
        for (String word : words) parseFaceWord(word, vertices, textures, normals, lineNumber);
        int count = vertices.size();
        if ((!textures.isEmpty() && textures.size() != count) || (!normals.isEmpty() && normals.size() != count)) {
            throw new ObjReaderException("Inconsistent face attributes.", lineNumber);
        }
        return new ParsedFace(vertices, textures, normals, lineNumber);
    }

    protected static void parseFaceWord(String word, List<Integer> vertices, List<Integer> textures,
                                        List<Integer> normals, int lineNumber) {
        String[] indices = word.split("/", -1);
        if (indices.length > 3) throw new ObjReaderException("Invalid face element: " + word, lineNumber);
        // Parse first, append second: a malformed element never partially changes the lists.
        int vertex = parseIndex(indices[0], lineNumber);
        Integer texture = indices.length >= 2 && !indices[1].isEmpty() ? parseIndex(indices[1], lineNumber) : null;
        Integer normal = indices.length == 3 ? parseIndex(indices[2], lineNumber) : null;
        if (indices.length == 2 && texture == null) throw new ObjReaderException("Missing texture index.", lineNumber);
        vertices.add(vertex);
        if (texture != null) textures.add(texture);
        if (normal != null) normals.add(normal);
    }

    private static int parseIndex(String value, int lineNumber) {
        try {
            int index = Integer.parseInt(value);
            if (index == 0 || index == Integer.MIN_VALUE) throw new NumberFormatException();
            return index - 1;
        } catch (NumberFormatException exception) {
            throw new ObjReaderException("Invalid OBJ index: '" + value + "' (expected a nonzero integer in range).", lineNumber);
        }
    }

    // Untrusted/relative/forward indices stay in this parser-local draft, never in Model/Polygon.
    private static final class GeometryDraft {
        private final List<Vector3f> vertices = new ArrayList<>();
        private final List<Vector2f> textureVertices = new ArrayList<>();
        private final List<Vector3f> normals = new ArrayList<>();
        private final List<ParsedFace> faces = new ArrayList<>();
        private boolean hasMaterialLibrary;
        private final Set<String> preservedOnlyFeatures = new LinkedHashSet<>();
    }

    private record ParsedFace(List<Integer> vertices, List<Integer> textures, List<Integer> normals, int lineNumber) {
    }
}
