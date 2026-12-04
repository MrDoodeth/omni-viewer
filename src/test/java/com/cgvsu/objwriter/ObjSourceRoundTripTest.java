package com.cgvsu.objwriter;

import com.cgvsu.math.Vector3f;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ObjSourceRoundTripTest {
    private static final String SOURCE = "\uFEFF# comment\r\nmtllib материалы.mtl\r\no Cube\r\n"
            + "v 0 0 0\r\nv 1 0 0\r\nv 0 1 0\r\ng front\r\ns 1\r\nusemtl red\r\n"
            + "f -3 -2 -1 # face\r\ncustom something\\\r\n more\r\n";

    @Test
    void preservesEntireOriginalDocumentIncludingUnknownRecordsAndLineEndings() {
        var model = ObjReader.read(SOURCE);
        assertEquals(SOURCE, ObjWriter.write(model));
        assertEquals(SOURCE, ObjWriter.write(ObjReader.read(ObjWriter.write(model))));
    }

    @Test
    void preservesVertexColorsAndThreeDimensionalTextureCoordinates() {
        String text = "# RGB and RGBA vertex extensions\n"
                + "v 0 0 0 1 0 0\nv 1 0 0 0 1 0 0.5\nv 0 1 0 0 0 1\n"
                + "vt 0.1 0.2 0.7\nvt 0.3 0.4 -1\nvt 0.5 0.6 2\n"
                + "f 1/1 2/2 3/3\n";
        var model = ObjReader.read(text);
        assertEquals(1, model.getVertex(1).x);
        assertEquals(.2f, model.getTextureVertex(0).y);
        assertEquals(text, ObjWriter.write(model));
        assertEquals(text, ObjWriter.write(ObjReader.read(ObjWriter.write(model))));
        assertEquals(java.util.List.of("vertex-color", "texture-coordinate-3d"), model.getObjSource().preservedOnlyFeatures());
        assertThrows(UnsupportedOperationException.class, () -> model.getObjSource().preservedOnlyFeatures().clear());
    }

    @Test
    void exposesPreservedButNotInterpretedDirectivesWithoutUiWarnings() {
        var model = ObjReader.read(SOURCE);
        assertEquals(java.util.List.of("mtllib", "o", "g", "s", "usemtl", "custom"),
                model.getObjSource().preservedOnlyFeatures());
    }

    @Test
    void sameDirectoryExportPreservesBytesAndDoesNotAlterExternalFiles(@TempDir Path directory) throws Exception {
        Path input = directory.resolve("исходник.obj");
        Path output = directory.resolve("копия.obj");
        Path material = directory.resolve("материалы.mtl");
        Files.writeString(input, SOURCE, StandardCharsets.UTF_8);
        Files.writeString(material, "newmtl red\nKd 1 0 0\n");
        ObjWriter.writeFile(output, ObjReader.readFile(input));
        assertArrayEquals(Files.readAllBytes(input), Files.readAllBytes(output));
        assertEquals("newmtl red\nKd 1 0 0\n", Files.readString(material));
    }

    @Test
    void rejectsChangedImportedGeometryWithoutDamagingDestination(@TempDir Path directory) throws Exception {
        Path input = directory.resolve("in.obj"), output = directory.resolve("out.obj");
        Files.writeString(input, SOURCE);
        Files.writeString(output, "keep");
        var model = ObjReader.readFile(input);
        model.setVertex(0, new Vector3f(2, 0, 0));
        assertThrows(ObjWriterException.class, () -> ObjWriter.write(model));
        assertThrows(ObjWriterException.class, () -> ObjWriter.writeFile(output, model));
        assertEquals("keep", Files.readString(output));
    }

    @Test
    void rejectsMaterialLibraryRelocationInsteadOfBreakingPaths(@TempDir Path directory) throws Exception {
        Path first = Files.createDirectory(directory.resolve("first"));
        Path second = Files.createDirectory(directory.resolve("second"));
        Path input = first.resolve("in.obj"), output = second.resolve("out.obj");
        Files.writeString(input, SOURCE);
        Files.writeString(output, "keep");
        assertThrows(ObjWriterException.class, () -> ObjWriter.writeFile(output, ObjReader.readFile(input)));
        assertEquals("keep", Files.readString(output));
        assertThrows(ObjWriterException.class, () -> ObjWriter.writeFile(output, ObjReader.read(SOURCE)));
    }

    @Test
    void relocatesGeometryWithoutMaterialLibraries(@TempDir Path directory) throws Exception {
        Path first = Files.createDirectory(directory.resolve("first"));
        Path second = Files.createDirectory(directory.resolve("second"));
        Path input = first.resolve("in.obj"), output = second.resolve("out.obj");
        String text = "# mesh\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";
        Files.writeString(input, text);
        ObjWriter.writeFile(output, ObjReader.readFile(input));
        assertEquals(text, Files.readString(output));
    }
}
