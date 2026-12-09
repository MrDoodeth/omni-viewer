package com.cgvsu.model;

import com.cgvsu.math.Vector3f;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.render_engine.MeshPreparationCache;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RenderPreparationTest {
    private static List<Vector3f> concaveVertices() {
        return List.of(new Vector3f(0, 0, 0), new Vector3f(3, 0, 0), new Vector3f(3, 3, 0),
                new Vector3f(2, 3, 0), new Vector3f(2, 1, 0), new Vector3f(1, 1, 0),
                new Vector3f(1, 3, 0), new Vector3f(0, 3, 0));
    }

    @Test
    void concavePolygonsPreserveAreaWindingAndCornerAttributes() {
        var vertices = concaveVertices();
        for (boolean reverse : new boolean[]{false, true}) {
            var indices = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7));
            if (reverse) Collections.reverse(indices);
            var polygon = new Polygon(indices, List.of(7, 6, 5, 4, 3, 2, 1, 0), List.of(1, 2, 3, 4, 5, 6, 7, 8));
            var triangles = Triangulator.triangulatePolygon(polygon, vertices);
            assertEquals(6, triangles.size());
            double area = 0;
            for (var triangle : triangles) {
                var ids = triangle.getVertexIndices();
                var a = vertices.get(ids.get(0));
                var b = vertices.get(ids.get(1));
                var c = vertices.get(ids.get(2));
                double signed = ((b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)) / 2;
                assertTrue(reverse ? signed < 0 : signed > 0);
                area += signed;
                for (int corner = 0; corner < 3; corner++) {
                    int originalCorner = indices.indexOf(ids.get(corner));
                    assertEquals(polygon.getTextureVertexIndices().get(originalCorner), triangle.getTextureVertexIndices().get(corner));
                    assertEquals(polygon.getNormalIndices().get(originalCorner), triangle.getNormalIndices().get(corner));
                }
            }
            assertEquals(reverse ? -7 : 7, area, 1e-6);
            assertEquals(8, polygon.getVertexIndices().size());
        }
    }

    @Test
    void triangulationProjectsOntoDominantPlaneAndIgnoresDegenerateFaces() {
        var yz = concaveVertices().stream().map(v -> new Vector3f(7, v.x, v.y)).toList();
        var polygon = new Polygon(List.of(0, 1, 2, 3, 4, 5, 6, 7));
        assertEquals(6, Triangulator.triangulatePolygon(polygon, yz).size());
        var line = List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(2, 0, 0));
        assertTrue(Triangulator.triangulatePolygon(new Polygon(List.of(0, 1, 2)), line).isEmpty());
        var collinearCorner = List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(2, 0, 0),
                new Vector3f(2, 2, 0), new Vector3f(0, 2, 0));
        double totalArea = 0;
        for (var triangle : Triangulator.triangulatePolygon(new Polygon(List.of(0, 1, 2, 3, 4)), collinearCorner)) {
            var ids = triangle.getVertexIndices();
            var a = collinearCorner.get(ids.get(0));
            var b = collinearCorner.get(ids.get(1));
            var c = collinearCorner.get(ids.get(2));
            double area = ((b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)) / 2;
            assertTrue(area > 0);
            totalArea += area;
        }
        assertEquals(4, totalArea, 1e-6);
    }

    @Test
    void preparedNormalsAreRecalculatedWithoutTouchingSourceOrExport() {
        var source = ObjReader.read("v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nv 9 9 9\nvn 0 0 -9\nf 1//1 2//1 3//1 4//1");
        String original = ObjWriter.write(source);
        long revision = source.getRevision();
        var prepared = new TriangulatedModel(source);
        assertEquals(2, prepared.getTriangles().size());
        assertEquals(new Vector3f(0, 0, 1), prepared.getNormals().get(0));
        assertEquals(new Vector3f(0, 0, 0), prepared.getNormals().get(4));
        for (var triangle : prepared.getTriangles())
            assertEquals(triangle.getVertexIndices(), triangle.getNormalIndices());
        prepared.getTriangles().getFirst().setNormalIndices(List.of());
        assertFalse(prepared.getTriangles().getFirst().getNormalIndices().isEmpty());
        assertEquals(original, ObjWriter.write(source));
        assertEquals(revision, source.getRevision());
        assertEquals(4, source.getPolygon(0).getVertexIndices().size());
        assertThrows(UnsupportedOperationException.class, () -> prepared.getNormals().clear());
    }

    @Test
    void normalRecalculationHandlesZeroAreaAndCancellingFaces() {
        var source = new Model(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2)), new Polygon(List.of(2, 1, 0)), new Polygon(List.of(0, 0, 0))));
        for (var normal : NormalCalc.calculateVertexNormals(source)) assertEquals(new Vector3f(0, 0, 0), normal);
    }

    @Test
    void exampleMeshesPrepareWithoutChangingTheirObjGeometry() throws Exception {
        for (String name : List.of("Teapot.obj", "Torus.obj")) {
            try (var input = getClass().getResourceAsStream("/examples/" + name)) {
                assertNotNull(input);
                var source = ObjReader.read(new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                String original = ObjWriter.write(source);
                var prepared = new TriangulatedModel(source);
                assertFalse(prepared.getTriangles().isEmpty());
                assertEquals(source.getVertexCount(), prepared.getNormals().size());
                for (var normal : prepared.getNormals()) {
                    assertTrue(Float.isFinite(normal.length()));
                    assertTrue(normal.length() == 0 || Math.abs(normal.length() - 1) < 1e-5);
                }
                assertEquals(original, ObjWriter.write(source));
            }
        }
    }

    @Test
    void preparationCacheTracksModelIdentityAndRevisionNotCameraMotion() {
        var source = ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3");
        var cache = new MeshPreparationCache();
        var first = cache.prepare(source);
        assertSame(first, cache.prepare(source));
        var scene = new com.cgvsu.scene.SceneWorkspace().getActiveDocument();
        scene.installModel(source, java.nio.file.Path.of("model.obj"), 1);
        scene.getCamera().translate(new javax.vecmath.Vector3f(2, 0, 0));
        scene.getTransform().setTranslation(new javax.vecmath.Vector3f(3, 0, 0));
        assertSame(first, cache.prepare(scene.getModel()));
        var draft = new Model(source.getVertices(), source.getTextureVertices(), source.getNormals(), source.getPolygons());
        assertEquals(source.getRevision(), draft.getRevision());
        assertNotSame(first, cache.prepare(draft));
        draft.setVertex(0, new Vector3f(4, 0, 0));
        assertSame(first, cache.prepare(source));
        source.setVertex(0, new Vector3f(2, 0, 0));
        assertNotSame(first, cache.prepare(source));
        assertEquals(0, first.getVertices().getFirst().x);
    }
}
