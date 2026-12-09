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

/**
 * Task 3 writer tests adapted to the viewer's model classes, with validation/file tests added.
 */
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

    @Test
    void writesEmptyModelAsEmptyString() {
        assertEquals("", ObjWriter.write(new Model(), PRECISION));
        assertEquals("", ObjWriter.write(new Model()));
    }

    @Test
    void writesAllSupportedFaceForms() {
        Model model = completeTriangleModel();
        model.addPolygon(polygon(indices(0, 1, 2), indices(), indices()));
        model.addPolygon(polygon(indices(0, 1, 2), indices(2, 1, 0), indices()));
        model.addPolygon(polygon(indices(0, 1, 2), indices(), indices(0, 0, 0)));
        model.addPolygon(polygon(indices(0, 1, 2), indices(2, 1, 0), indices(0, 0, 0)));
        assertEquals(COMPLETE_OBJ, ObjWriter.write(model, PRECISION));
    }

    @Test
    void writesPolygonWithMoreThanThreeVerticesWithoutTriangulation() {
        Model model = new Model();
        model.setVertices(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0),
                new Vector3f(1, 1, 0), new Vector3f(0, 1, 0)));
        model.addPolygon(polygon(indices(0, 1, 2, 3), indices(), indices()));
        assertEquals("""
                v 0.000000 0.000000 0.000000
                v 1.000000 0.000000 0.000000
                v 1.000000 1.000000 0.000000
                v 0.000000 1.000000 0.000000
                f 1 2 3 4
                """, ObjWriter.write(model, PRECISION));
    }

    @Test
    void numberFormattingDoesNotDependOnDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            Model model = new Model();
            model.addVertex(new Vector3f(1.5f, -2.25f, -0.0f));
            assertEquals("v 1.500000 -2.250000 -0.000000\n", ObjWriter.write(model, PRECISION));
            assertEquals("v 1.5 -2.25 -0.0\n", ObjWriter.write(model));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void roundsCoordinatesToSixDecimalPlaces() {
        Model model = new Model();
        model.addVertex(new Vector3f(1.2345678f, -1.2345678f, 0));
        assertEquals("v 1.234568 -1.234568 0.000000\n", ObjWriter.write(model, PRECISION));
    }

    @Test
    void rejectsNullModelAndInvalidPrecision() {
        var exception = assertThrows(ObjWriterException.class, () -> ObjWriter.write(null, PRECISION));
        assertEquals("Failed to write OBJ model. Model must not be null.", exception.getMessage());
        exception = assertThrows(ObjWriterException.class, () -> ObjWriter.write(new Model(), -1));
        assertEquals("Failed to write OBJ model. Precision must not be negative.", exception.getMessage());
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(new Model(), Integer.MAX_VALUE));
    }

    @Test
    void writerAndReaderRoundTripKeepsCanonicalRepresentation() {
        Model model = completeTriangleModel();
        model.addPolygon(polygon(indices(0, 1, 2), indices(0, 1, 2), indices(0, 0, 0)));
        String serialized = ObjWriter.write(model, PRECISION);
        assertEquals(serialized, ObjWriter.write(ObjReader.read(serialized), PRECISION));
    }

    @Test
    void readerAndWriterPreserveCanonicalObjWithEveryFaceForm() {
        assertEquals(COMPLETE_OBJ, ObjWriter.write(ObjReader.read(COMPLETE_OBJ), PRECISION));
    }

    @Test
    void defaultExportPreservesSmallAndLargeFloatsExactly() {
        Model model = completeTriangleModel();
        model.setVertex(0, new Vector3f(Float.MIN_VALUE, Float.MAX_VALUE, -0.0f));
        model.setVertex(1, new Vector3f(1.2345678f, -1e-20f, 1e20f));
        model.addPolygon(polygon(indices(0, 1, 2), indices(), indices()));
        Model restored = ObjReader.read(ObjWriter.write(model));
        assertModelEquals(model, restored);
    }

    @Test
    void exampleModelsSurviveRoundTripWithoutChangingData() throws IOException {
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

    @Test
    void invalidEditsAreRejectedBeforeTheyCanReachWriter() {
        Model model = ObjReader.read(COMPLETE_OBJ);
        String original = ObjWriter.write(model);
        assertThrows(IllegalArgumentException.class, () -> model.setPolygon(0, new Polygon(List.of(0, 1, 3))));
        assertThrows(IllegalArgumentException.class, () -> model.setVertices(List.of(new Vector3f(0, 0, 0))));
        assertThrows(IllegalArgumentException.class, () -> model.setPolygons(null));
        assertEquals(original, ObjWriter.write(model));
    }

    @Test
    void editsToDetachedDataCannotCorruptExport() {
        Model model = ObjReader.read(COMPLETE_OBJ);
        assertThrows(UnsupportedOperationException.class,
                () -> model.getVertices().set(0, new Vector3f(Float.NaN, 0, 0)));
        assertThrows(UnsupportedOperationException.class,
                () -> model.getNormals().set(0, new Vector3f(0, 0, Float.POSITIVE_INFINITY)));
        assertThrows(UnsupportedOperationException.class,
                () -> model.getTextureVertices().set(0, new Vector2f(Float.NaN, 0)));
        model.getPolygon(0).setVertexIndices(List.of(0, 1, 999));
        assertEquals(COMPLETE_OBJ, ObjWriter.write(model, PRECISION));
    }

    @Test
    void writesNewUtf8FileAndNeverReplacesIt(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("моя модель.obj");
        Model model = ObjReader.read(COMPLETE_OBJ);
        ObjWriter.writeFile(file, model);
        assertModelEquals(model, ObjReader.readFile(file));
        assertThrows(java.nio.file.FileAlreadyExistsException.class,
                () -> ObjWriter.writeFile(file, ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3")));
        assertEquals(4, ObjReader.readFile(file).getPolygonCount());
        try (var files = Files.list(directory)) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void streamsProgrammaticallyCreatedGeometryToFile(@TempDir Path directory) throws IOException {
        Model model = completeTriangleModel();
        model.addPolygon(polygon(indices(0, 1, 2), indices(0, 1, 2), indices(0, 0, 0)));
        Path file = directory.resolve("generated.obj");
        ObjWriter.writeFile(file, model);
        assertEquals(ObjWriter.write(model), Files.readString(file));
        assertModelEquals(model, ObjReader.readFile(file));
    }

    @Test
    void failedSaveDoesNotDestroyExistingDestination(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("existing.obj");
        Files.writeString(file, "original content");
        assertThrows(ObjWriterException.class, () -> ObjWriter.writeFile(file, null));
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
        model.setVertices(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)));
        model.setTextureVertices(List.of(new Vector2f(0, 0), new Vector2f(1, 0), new Vector2f(0, 1)));
        model.addNormal(new Vector3f(0, 0, 1));
        return model;
    }

    private static Polygon polygon(ArrayList<Integer> vertices, ArrayList<Integer> textures, ArrayList<Integer> normals) {
        return new Polygon(vertices, textures, normals);
    }

    private static ArrayList<Integer> indices(Integer... values) {
        return new ArrayList<>(List.of(values));
    }

    private static void assertModelEquals(Model expected, Model actual) {
        assertEquals(expected.getVertexCount(), actual.getVertexCount());
        for (int i = 0; i < expected.getVertexCount(); i++) {
            assertEquals(expected.getVertex(i).x, actual.getVertex(i).x);
            assertEquals(expected.getVertex(i).y, actual.getVertex(i).y);
            assertEquals(expected.getVertex(i).z, actual.getVertex(i).z);
        }
        assertEquals(expected.getNormalCount(), actual.getNormalCount());
        for (int i = 0; i < expected.getNormalCount(); i++) {
            assertEquals(expected.getNormal(i).x, actual.getNormal(i).x);
            assertEquals(expected.getNormal(i).y, actual.getNormal(i).y);
            assertEquals(expected.getNormal(i).z, actual.getNormal(i).z);
        }
        assertEquals(expected.getTextureVertexCount(), actual.getTextureVertexCount());
        for (int i = 0; i < expected.getTextureVertexCount(); i++) {
            assertEquals(expected.getTextureVertex(i).x, actual.getTextureVertex(i).x);
            assertEquals(expected.getTextureVertex(i).y, actual.getTextureVertex(i).y);
        }
        assertEquals(expected.getPolygonCount(), actual.getPolygonCount());
        for (int i = 0; i < expected.getPolygonCount(); i++) {
            assertEquals(expected.getPolygon(i).getVertexIndices(), actual.getPolygon(i).getVertexIndices());
            assertEquals(expected.getPolygon(i).getTextureVertexIndices(), actual.getPolygon(i).getTextureVertexIndices());
            assertEquals(expected.getPolygon(i).getNormalIndices(), actual.getPolygon(i).getNormalIndices());
        }
    }
}
