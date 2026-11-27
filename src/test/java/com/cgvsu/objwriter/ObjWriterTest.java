package com.cgvsu.objwriter;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/** Task 3 writer tests adapted to the viewer's model classes, with validation/file tests added. */
class ObjWriterTest {
    private static final int PRECISION = 6;
    private static final String COMPLETE_OBJ = """
            v 0.000000 0.000000 0.000000
            v 1.000000 0.000000 0.000000
            v 0.000000 1.000000 0.000000
            vt 0.000000 0.000000
            vt 1.000000 0.000000
            vt 0.000000 1.000000
            vn 0.000000 0.000000 1.000000
            f 1 2 3
            f 1/3 2/2 3/1
            f 1//1 2//1 3//1
            f 1/3/1 2/2/1 3/1/1
            """;

    @Test void writesEmptyModelAsEmptyString() {
        assertEquals("", ObjWriter.write(new Model(), PRECISION));
        assertEquals("", ObjWriter.write(new Model()));
    }

    @Test void writesAllSupportedFaceForms() {
        Model model = completeTriangleModel();
        model.polygons.add(polygon(indices(0, 1, 2), indices(), indices()));
        model.polygons.add(polygon(indices(0, 1, 2), indices(2, 1, 0), indices()));
        model.polygons.add(polygon(indices(0, 1, 2), indices(), indices(0, 0, 0)));
        model.polygons.add(polygon(indices(0, 1, 2), indices(2, 1, 0), indices(0, 0, 0)));
        assertEquals(COMPLETE_OBJ, ObjWriter.write(model, PRECISION));
    }

    @Test void writesPolygonWithMoreThanThreeVerticesWithoutTriangulation() {
        Model model = new Model();
        model.vertices.addAll(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0),
                new Vector3f(1, 1, 0), new Vector3f(0, 1, 0)));
        model.polygons.add(polygon(indices(0, 1, 2, 3), indices(), indices()));
        assertEquals("""
                v 0.000000 0.000000 0.000000
                v 1.000000 0.000000 0.000000
                v 1.000000 1.000000 0.000000
                v 0.000000 1.000000 0.000000
                f 1 2 3 4
                """, ObjWriter.write(model, PRECISION));
    }

    @Test void numberFormattingDoesNotDependOnDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            Model model = new Model();
            model.vertices.add(new Vector3f(1.5f, -2.25f, -0.0f));
            assertEquals("v 1.500000 -2.250000 -0.000000\n", ObjWriter.write(model, PRECISION));
            assertEquals("v 1.5 -2.25 -0.0\n", ObjWriter.write(model));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test void roundsCoordinatesToSixDecimalPlaces() {
        Model model = new Model();
        model.vertices.add(new Vector3f(1.2345678f, -1.2345678f, 0));
        assertEquals("v 1.234568 -1.234568 0.000000\n", ObjWriter.write(model, PRECISION));
    }

    @Test void rejectsNullModelAndInvalidPrecision() {
        var exception = assertThrows(ObjWriterException.class, () -> ObjWriter.write(null, PRECISION));
        assertEquals("Failed to write OBJ model. Model must not be null.", exception.getMessage());
        exception = assertThrows(ObjWriterException.class, () -> ObjWriter.write(new Model(), -1));
        assertEquals("Failed to write OBJ model. Precision must not be negative.", exception.getMessage());
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(new Model(), Integer.MAX_VALUE));
    }

    @Test void writerAndReaderRoundTripKeepsCanonicalRepresentation() {
        Model model = completeTriangleModel();
        model.polygons.add(polygon(indices(0, 1, 2), indices(0, 1, 2), indices(0, 0, 0)));
        String serialized = ObjWriter.write(model, PRECISION);
        assertEquals(serialized, ObjWriter.write(ObjReader.read(serialized), PRECISION));
    }

    @Test void readerAndWriterPreserveCanonicalObjWithEveryFaceForm() {
        assertEquals(COMPLETE_OBJ, ObjWriter.write(ObjReader.read(COMPLETE_OBJ), PRECISION));
    }

    @Test void defaultExportPreservesSmallAndLargeFloatsExactly() {
        Model model = completeTriangleModel();
        model.vertices.set(0, new Vector3f(Float.MIN_VALUE, Float.MAX_VALUE, -0.0f));
        model.vertices.set(1, new Vector3f(1.2345678f, -1e-20f, 1e20f));
        model.polygons.add(polygon(indices(0, 1, 2), indices(), indices()));
        Model restored = ObjReader.read(ObjWriter.write(model));
        assertModelEquals(model, restored);
    }

    @Test void exampleModelsSurviveRoundTripWithoutChangingData() throws IOException {
        for (String name : List.of("triangle.obj", "Teapot.obj", "Torus.obj")) {
            try (var input = getClass().getResourceAsStream("/examples/" + name)) {
                assertNotNull(input, name);
                Model original = ObjReader.read(new String(input.readAllBytes(), StandardCharsets.UTF_8));
                String serialized = ObjWriter.write(original);
                Model restored = ObjReader.read(serialized);
                assertModelEquals(original, restored);
                assertEquals(serialized, ObjWriter.write(restored));
            }
        }
    }

    @Test void rejectsMalformedModelWithoutMutatingIt() {
        Model model = completeTriangleModel();
        var face = polygon(indices(0, 1, 2), indices(0, 1), indices());
        model.polygons.add(face);
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        assertEquals(List.of(0, 1), face.getTextureVertexIndices());
        face.setTextureVertexIndices(indices());
        face.setVertexIndices(indices(-1, 1, 2));
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        face.setVertexIndices(indices(0, 1, 3));
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        face.setVertexIndices(indices(0, 1, 2));
        face.setNormalIndices(indices(0, 0, 1));
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        face.setNormalIndices(indices());
        face.setTextureVertexIndices(indices(0, 1, 3));
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        face.setTextureVertexIndices(null);
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        model.polygons.set(0, null);
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
    }

    @Test void rejectsNonFiniteAndNullCoordinates() {
        Model model = completeTriangleModel();
        model.vertices.getFirst().x = Float.NaN;
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        model.vertices.getFirst().x = 0;
        model.normals.getFirst().z = Float.POSITIVE_INFINITY;
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        model.normals.clear();
        model.textureVertices.set(0, null);
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        model.textureVertices.clear();
        model.vertices.set(0, null);
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        model.vertices = null;
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
    }

    @Test void writesAndReplacesUtf8FileWithCyrillicPath(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("моя модель.obj");
        Model model = ObjReader.read(COMPLETE_OBJ);
        ObjWriter.writeFile(file, model);
        assertModelEquals(model, ObjReader.readFile(file));
        ObjWriter.writeFile(file, ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"));
        assertEquals(1, ObjReader.readFile(file).polygons.size());
        try (var files = Files.list(directory)) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test void failedSaveDoesNotDestroyExistingDestination(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("existing.obj");
        Files.writeString(file, "original content");
        Model invalid = new Model();
        invalid.vertices.add(new Vector3f(Float.NaN, 0, 0));
        assertThrows(ObjWriterException.class, () -> ObjWriter.writeFile(file, invalid));
        assertEquals("original content", Files.readString(file));
        Path folder = directory.resolve("not-a-file.obj");
        Files.createDirectory(folder);
        Files.writeString(folder.resolve("keep.txt"), "keep");
        assertThrows(IOException.class, () -> ObjWriter.writeFile(folder, new Model()));
        assertEquals("keep", Files.readString(folder.resolve("keep.txt")));
        try (var files = Files.list(directory)) {
            assertEquals(2, files.count()); // Temporary file has been removed after the I/O failure.
        }
    }

    private static Model completeTriangleModel() {
        Model model = new Model();
        model.vertices.addAll(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)));
        model.textureVertices.addAll(List.of(new Vector2f(0, 0), new Vector2f(1, 0), new Vector2f(0, 1)));
        model.normals.add(new Vector3f(0, 0, 1));
        return model;
    }

    private static Polygon polygon(ArrayList<Integer> vertices, ArrayList<Integer> textures, ArrayList<Integer> normals) {
        Polygon polygon = new Polygon();
        polygon.setVertexIndices(vertices);
        polygon.setTextureVertexIndices(textures);
        polygon.setNormalIndices(normals);
        return polygon;
    }

    private static ArrayList<Integer> indices(Integer... values) {
        return new ArrayList<>(List.of(values));
    }

    private static void assertModelEquals(Model expected, Model actual) {
        assertEquals(expected.vertices.size(), actual.vertices.size());
        for (int i = 0; i < expected.vertices.size(); i++) {
            assertEquals(expected.vertices.get(i).x, actual.vertices.get(i).x);
            assertEquals(expected.vertices.get(i).y, actual.vertices.get(i).y);
            assertEquals(expected.vertices.get(i).z, actual.vertices.get(i).z);
        }
        assertEquals(expected.normals.size(), actual.normals.size());
        for (int i = 0; i < expected.normals.size(); i++) {
            assertEquals(expected.normals.get(i).x, actual.normals.get(i).x);
            assertEquals(expected.normals.get(i).y, actual.normals.get(i).y);
            assertEquals(expected.normals.get(i).z, actual.normals.get(i).z);
        }
        assertEquals(expected.textureVertices.size(), actual.textureVertices.size());
        for (int i = 0; i < expected.textureVertices.size(); i++) {
            assertEquals(expected.textureVertices.get(i).x, actual.textureVertices.get(i).x);
            assertEquals(expected.textureVertices.get(i).y, actual.textureVertices.get(i).y);
        }
        assertEquals(expected.polygons.size(), actual.polygons.size());
        for (int i = 0; i < expected.polygons.size(); i++) {
            assertEquals(expected.polygons.get(i).getVertexIndices(), actual.polygons.get(i).getVertexIndices());
            assertEquals(expected.polygons.get(i).getTextureVertexIndices(), actual.polygons.get(i).getTextureVertexIndices());
            assertEquals(expected.polygons.get(i).getNormalIndices(), actual.polygons.get(i).getNormalIndices());
        }
    }
}
