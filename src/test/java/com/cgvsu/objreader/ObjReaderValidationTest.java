package com.cgvsu.objreader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ObjReaderValidationTest {
    private static final String VERTICES = "v 0 0 0\nv 1 0 0\nv 0 1 0\n";
    private static final String ATTRIBUTES = "vt 0 0\nvt 1 0\nvt 0 1\nvn 0 0 1\n";

    @Test
    void rejectsNullAndMissingGeometry() {
        assertThrows(ObjReaderException.class, () -> ObjReader.read(null));
        assertThrows(ObjReaderException.class, () -> ObjReader.read("# nothing\n"));
        assertThrows(ObjReaderException.class, () -> ObjReader.read(VERTICES));
        assertThrows(ObjReaderException.class, () -> ObjReader.read("f 1 2 3"));
    }

    @Test
    void supportsBomCrLfTabsCommentsAndContinuations() {
        var model = ObjReader.read("\uFEFF# model\r\n\tv 0 0 0\r\nv 1 0 0\r\nv 0 1 0\r\nf 1 \\\r\n 2 3 # face\r\n");
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
    }

    @Test
    void preservesOriginalPolygonsAndAllFourFaceForms() {
        var model = ObjReader.read(VERTICES + ATTRIBUTES + "f 1 2 3 1\nf 1/1 2/2 3/3\nf 1//1 2//1 3//1\nf 1/1/1 2/2/1 3/3/1\n");
        assertEquals(4, model.getPolygonCount());
        assertEquals(4, model.getPolygon(0).getVertexIndices().size());
        assertTrue(model.getPolygon(0).getTextureVertexIndices().isEmpty());
        assertEquals(List.of(0, 1, 2), model.getPolygon(1).getTextureVertexIndices());
        assertEquals(List.of(0, 0, 0), model.getPolygon(2).getNormalIndices());
        assertEquals(List.of(0, 1, 2), model.getPolygon(3).getTextureVertexIndices());
    }

    @Test
    void resolvesEachRelativeIndexAgainstItsOwnListAtFaceTime() {
        var model = ObjReader.read(VERTICES + ATTRIBUTES + "f -3/-3/-1 -2/-2/-1 -1/-1/-1\nv 9 9 9\nvt 9 9\nvn 1 0 0");
        var face = model.getPolygon(0);
        assertEquals(List.of(0, 1, 2), face.getVertexIndices());
        assertEquals(List.of(0, 1, 2), face.getTextureVertexIndices());
        assertEquals(List.of(0, 0, 0), face.getNormalIndices());
    }

    @Test
    void validatesPositiveForwardReferencesAfterReadingFile() {
        var model = ObjReader.read("f 1/1/1 2/2/1 3/3/1\n" + VERTICES + ATTRIBUTES);
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
        var exception = assertThrows(ObjReaderException.class, () -> ObjReader.read("f 1 2 4\n" + VERTICES));
        assertTrue(exception.getMessage().contains("line: 1."));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "f 0 2 3", "f -4 -2 -1", "f 2147483648 2 3", "f -2147483648 2 3", "f 2147483647 2 3",
            "f 1 2", "f 1/ 2/ 3/", "f 1// 2// 3//", "f /1 2/2 3/3", "f 1/1/1/1 2 3",
            "f 1/1 2 3", "f 1//1 2 3", "f 1/1/1 2/2 3/3", "f 1/0 2/2 3/3",
            "f 1/4 2/2 3/3", "f 1//2 2//1 3//1", "f 1/-4 2/-2 3/-1", "f 1//-2 2//-1 3//-1"
    })
    void rejectsInvalidFacesWithTheirLineNumber(String face) {
        var exception = assertThrows(ObjReaderException.class, () -> ObjReader.read(VERTICES + ATTRIBUTES + face));
        assertTrue(exception.getMessage().contains("line: 8."), exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "v 1 2", "v 1 2 3 4 5", "v NaN 0 0", "v Infinity 0 0", "v 1e400 0 0", "v a 0 0",
            "v 1 2 3 0", "v 1 2 3 NaN", "v 3e308 0 0 1e-20",
            "v 0 0 0 1 NaN 0", "v 0 0 0 1 1 1 Infinity",
            "vt", "vt 0 0 0 0", "vt NaN 0", "vt 0 0 Infinity",
            "vn 0 1", "vn 0 0 1 2", "vn 0 Infinity 0"
    })
    void rejectsMalformedCoordinates(String record) {
        var exception = assertThrows(ObjReaderException.class, () -> ObjReader.read(record + "\n" + VERTICES + "f 1 2 3"));
        assertTrue(exception.getMessage().contains("line: 1."));
    }

    @Test
    void supportsScientificNotationAndOptionalCoordinates() {
        var model = ObjReader.read("v 2e0 -4 6 2\nv 1 0 0\nv 0 1 0\nvt .5\nvt 2 -1 0\nf 1/1 2/2 3/1");
        assertEquals(1, model.getVertex(0).x);
        assertEquals(-2, model.getVertex(0).y);
        assertEquals(3, model.getVertex(0).z);
        assertEquals(0, model.getTextureVertex(0).y);
        assertEquals(-1, model.getTextureVertex(1).y); // UVs need not belong to [0, 1].
    }

    @Test
    void preservesDoublePrecisionAcrossImportAndExport() {
        var model = ObjReader.read("v 1.23456789012345 0 0\nv 1e100 0 0\nv 0 1 0\nvt .123456789012345 .987654321098765\nf 1/1 2/1 3/1");
        assertEquals(1.23456789012345, model.getVertex(0).x);
        assertEquals(1e100, model.getVertex(1).x);
        assertEquals(.123456789012345, model.getTextureVertex(0).x);
        var restored = ObjReader.read(com.cgvsu.objwriter.ObjWriter.write(model));
        assertEquals(model.getVertices(), restored.getVertices());
        assertEquals(model.getTextureVertices(), restored.getTextureVertices());
    }

    @Test
    void reportsContinuationErrorsAtStartingPhysicalLine() {
        var exception = assertThrows(ObjReaderException.class, () -> ObjReader.read(VERTICES + "f 1 \\\n2 bad"));
        assertTrue(exception.getMessage().contains("line: 4."));
        assertThrows(ObjReaderException.class, () -> ObjReader.read(VERTICES + "f 1 2 \\"));
    }

    @Test
    void malformedFaceWordDoesNotPartiallyAppendIndices() {
        var vertices = new ArrayList<Integer>();
        var textures = new ArrayList<Integer>();
        var normals = new ArrayList<Integer>();
        assertThrows(ObjReaderException.class, () -> ObjReader.parseFaceWord("1/2/no", vertices, textures, normals, 1));
        assertTrue(vertices.isEmpty());
        assertTrue(textures.isEmpty());
        assertTrue(normals.isEmpty());
    }

    @Test
    void ignoresUnsupportedNonGeometryRecords() {
        var model = ObjReader.read("mtllib материал.mtl\no Object\ng group\nusemtl paint\ns 1\n" + VERTICES + "f 1 2 3");
        assertEquals(1, model.getPolygonCount());
    }

    @Test
    void propagatesIoFailureAndDoesNotCloseCallerReader() throws IOException {
        StringReader source = new StringReader(VERTICES + "f 1 2 3");
        ObjReader.readFrom(source);
        assertEquals(-1, source.read()); // A closed StringReader would throw IOException.
        assertThrows(IOException.class, () -> ObjReader.readFrom(new java.io.Reader() {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("read failure");
            }

            @Override
            public void close() {
                fail("Reader must not be closed");
            }
        }));
    }

    @Test
    void readsUtf8FileWithSpacesAndCyrillicPath(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("модель с пробелами.obj");
        Files.writeString(file, VERTICES + "f 1 2 3");
        assertEquals(3, ObjReader.readFile(file).getVertexCount());
        assertThrows(IOException.class, () -> ObjReader.readFile(directory.resolve("missing.obj")));
    }
}
