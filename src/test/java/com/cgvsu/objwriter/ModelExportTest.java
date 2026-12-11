package com.cgvsu.objwriter;

import com.cgvsu.editor.MeshTopology;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.scene.ModelTransform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.cgvsu.math.Vector3f;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ModelExportTest {
    private static final String SOURCE = "# source\nmtllib paint.mtl\no mesh\n"
            + "v 0 0 0\nv 1 0 0\nv 0 1 0\nv 1 1 0\n"
            + "vt 0 0\nvt 1 0\nvt 0 1\nvn 0 0 1\n"
            + "usemtl paint\nf 1/1/1 2/2/1 3/3/1\nf 2/2/1 4/1/1 3/3/1\n";

    @Test
    void exportsEditedImportedGeometryToAnotherFolder(@TempDir Path directory) throws Exception {
        Path source = directory.resolve("source.obj");
        Files.writeString(source, SOURCE);
        var model = ObjReader.readFile(source);
        MeshTopology.delete(model, Set.of(0), Set.of(), Set.of());
        var transform = new ModelTransform();
        transform.setScale(new Vector3f(2, 3, 4));
        transform.setRotation(new Vector3f(0, 0, (float) (Math.PI / 2)));
        transform.setTranslation(new Vector3f(10, 20, 30));
        Path exported = Files.createDirectory(directory.resolve("new folder")).resolve("edited.obj");
        ObjWriter.writeFile(exported, transform.applyTo(model));
        var restored = ObjReader.readFile(exported);
        assertEquals(3, restored.getVertexCount());
        assertEquals(1, restored.getPolygonCount());
        assertEquals(List.of(0, 2, 1), restored.getPolygon(0).getVertexIndices());
        assertEquals(10, restored.getVertex(0).x, 1e-5);
        assertEquals(18, restored.getVertex(0).y, 1e-5);
        assertEquals(30, restored.getVertex(0).z, 1e-5);
        assertEquals(1, model.getVertex(0).x); // No transform baked into live geometry.
        assertEquals(SOURCE, Files.readString(source));
        assertFalse(Files.readString(exported).contains("mtllib"));
        assertFalse(Files.readString(exported).contains("usemtl"));
    }

    @Test
    void faceDeletionAndEmptyGeometryCanBeWritten(@TempDir Path directory) throws Exception {
        var model = ObjReader.read(SOURCE);
        MeshTopology.delete(model, Set.of(), Set.of(), Set.of(0));
        Path file = directory.resolve("faces.obj");
        ObjWriter.writeFile(file, model);
        assertEquals(1, ObjReader.readFile(file).getPolygonCount());
        assertEquals(3, ObjReader.readFile(file).getVertexCount());
        MeshTopology.delete(model, Set.of(), Set.of(), Set.of(0));
        assertEquals(0, model.getVertexCount());
        ObjWriter.writeFile(directory.resolve("empty.obj"), model);
        assertFalse(Files.readString(directory.resolve("empty.obj")).contains("f "));
    }

    @Test
    void normalUsesInverseTransposeAndMirroringReversesAllCornerIndices() {
        var model = ObjReader.read(SOURCE);
        model.setNormal(0, new com.cgvsu.math.Vector3f(1, 1, 0));
        var transform = new ModelTransform();
        transform.setScale(new Vector3f(-2, 1, 1));
        var exported = transform.applyTo(model);
        var normal = exported.getNormal(0);
        assertEquals(-1 / Math.sqrt(5), normal.x, 1e-6);
        assertEquals(2 / Math.sqrt(5), normal.y, 1e-6);
        assertEquals(List.of(2, 1, 0), exported.getPolygon(0).getVertexIndices());
        assertEquals(List.of(2, 1, 0), exported.getPolygon(0).getTextureVertexIndices());
        assertEquals(List.of(0, 0, 0), exported.getPolygon(0).getNormalIndices());
    }

    @Test
    void zeroScaleExportsCollapsedGeometryWithoutInvalidNormals() {
        var transform = new ModelTransform();
        transform.setScale(new Vector3f(0, 1, 1));
        var exported = transform.applyTo(ObjReader.read(SOURCE));
        assertEquals(0, exported.getNormalCount());
        assertTrue(exported.getPolygon(0).getNormalIndices().isEmpty());
        assertEquals(0, exported.getVertex(1).x);
        assertDoesNotThrow(() -> ObjWriter.write(exported));
    }

    @Test
    void repeatedExportsDoNotAccumulateTransforms() {
        var transform = new ModelTransform();
        transform.setTranslation(new Vector3f(2, 3, 4));
        var model = ObjReader.read(SOURCE);
        assertEquals(ObjWriter.write(transform.applyTo(model)), ObjWriter.write(transform.applyTo(model)));
        assertEquals(0, model.getVertex(0).x);
    }

    @Test
    void transformedSnapshotKeepsVectorCoordinatesConsistentAndIndependent() {
        var model = ObjReader.read(SOURCE);
        long revision = model.getRevision();
        var transform = new ModelTransform();
        transform.setScale(new Vector3f(2, 3, 4));
        transform.setTranslation(new Vector3f(10, 20, 30));

        var exported = transform.applyTo(model);
        var vertex = exported.getVertex(1);
        assertEquals(12, vertex.x);
        assertEquals(vertex.x, vertex.at(0));
        assertEquals(vertex.y, vertex.at(1));
        assertEquals(vertex.z, vertex.at(2));
        assertEquals(new com.cgvsu.math.Vector3f(24, 40, 60), vertex.multiply(2));
        var normal = exported.getNormal(0);
        assertEquals(new com.cgvsu.math.Vector3f(0, 0, 1), normal);
        assertEquals(normal.z, normal.at(2));
        assertEquals(revision, model.getRevision());

        model.setVertex(1, new com.cgvsu.math.Vector3f(99, 0, 0));
        model.setNormal(0, new com.cgvsu.math.Vector3f(1, 0, 0));
        assertEquals(vertex, exported.getVertex(1));
        assertEquals(normal, exported.getNormal(0));
        exported.setVertex(0, new com.cgvsu.math.Vector3f(-99, 0, 0));
        assertEquals(new com.cgvsu.math.Vector3f(0, 0, 0), model.getVertex(0));
    }

    @Test
    void normalRotatesWithModelButIsNotTranslated() {
        var transform = new ModelTransform();
        transform.setRotation(new Vector3f((float) (Math.PI / 2), 0, 0));
        transform.setTranslation(new Vector3f(10, 20, 30));
        var normal = transform.applyTo(ObjReader.read(SOURCE)).getNormal(0);
        assertEquals(0, normal.x, 1e-6);
        assertEquals(1, normal.y, 1e-6);
        assertEquals(0, normal.z, 1e-6);
    }
}
