package com.cgvsu.editing;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.render_engine.GraphicConveyor;
import org.junit.jupiter.api.Test;

import javax.vecmath.Matrix4f;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MeshPickerTest {
    private Model triangle() {
        return new Model(List.of(new Vector3f(-.5f, -.5f, 0), new Vector3f(.5f, -.5f, 0), new Vector3f(0, .5f, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2))));
    }

    private Matrix4f identity() {
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        return m;
    }

    @Test
    void hitPayloadMustMatchItsSelectionMode() {
        assertThrows(IllegalArgumentException.class, () -> new MeshPicker.Hit(MeshPicker.Mode.VERTICES, -1, null));
        assertThrows(IllegalArgumentException.class,
                () -> new MeshPicker.Hit(MeshPicker.Mode.FACES, 0, new MeshTopology.Edge(0, 1)));
        assertThrows(IllegalArgumentException.class, () -> new MeshPicker.Hit(MeshPicker.Mode.EDGES, 0, null));
        assertThrows(NullPointerException.class, () -> new MeshPicker.Hit(null, 0, null));
    }

    @Test
    void picksNearestProjectedVertexWithPixelToleranceAndStableTieBreak() {
        var frame = new MeshPicker(triangle()).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.vertex(0), frame.pick(MeshPicker.Mode.VERTICES, 54, 153, false));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, 60, 160, true));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, -1, 50, true));
    }

    @Test
    void picksEdgesIncludingClosingEdgeAndFaceInterior() {
        var frame = new MeshPicker(triangle()).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.edge(new MeshTopology.Edge(0, 1)), frame.pick(MeshPicker.Mode.EDGES, 100, 152, false));
        assertEquals(MeshPicker.Hit.edge(new MeshTopology.Edge(2, 0)), frame.pick(MeshPicker.Mode.EDGES, 75, 100, false));
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 100, false));
        assertNull(frame.pick(MeshPicker.Mode.FACES, 10, 10, false));
    }

    @Test
    void facePickingUsesBoundingHierarchyAcrossLargeOverlappingMeshes() {
        var vertices = new java.util.ArrayList<Vector3f>();
        var faces = new java.util.ArrayList<Polygon>();
        for (int face = 0; face < 12; face++) {
            float z = -.8f + face * .1f;
            int first = vertices.size();
            vertices.add(new Vector3f(-.5f, -.5f, z));
            vertices.add(new Vector3f(.5f, -.5f, z));
            vertices.add(new Vector3f(0, .5f, z));
            faces.add(new Polygon(List.of(first, first + 1, first + 2)));
        }
        var frame = new MeshPicker(new Model(vertices, List.of(), List.of(), faces)).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 100, false));
    }

    @Test
    void hiddenVertexAndEdgeRequireXrayAndNearestFaceWinsWithoutZbuffer() {
        Model model = triangle();
        model.addVertex(new Vector3f(0, 0, .5f));
        model.addVertex(new Vector3f(.1f, 0, .5f));
        model.addVertex(new Vector3f(0, .1f, .5f));
        model.addPolygon(new Polygon(List.of(3, 4, 5)));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertFalse(frame.visibleVertex(3));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, 100, 100, false));
        assertEquals(MeshPicker.Hit.vertex(3), frame.pick(MeshPicker.Mode.VERTICES, 100, 100, true));
        assertNull(frame.pick(MeshPicker.Mode.EDGES, 105, 100, false));
        assertNotNull(frame.pick(MeshPicker.Mode.EDGES, 105, 100, true));
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 102, 98, false));
    }

    @Test
    void projectionUsesModelTransformAndPerspective() {
        Matrix4f mvp = GraphicConveyor.perspective(1, 1, .1f, 100);
        Matrix4f translation = identity();
        translation.m23 = 3;
        translation.m03 = .4f;
        mvp.mul(translation);
        var frame = new MeshPicker(triangle()).frame(mvp, 801, 801);
        var p = frame.vertex(0);
        assertNotNull(p);
        assertEquals(MeshPicker.Hit.vertex(0), frame.pick(MeshPicker.Mode.VERTICES, p.x(), p.y(), false));
        assertNotNull(frame.pick(MeshPicker.Mode.FACES, frame.vertex(2).x(), 400, false));
    }

    @Test
    void concaveFaceDoesNotSelectEmptyNotchInEitherWinding() {
        var vertices = List.of(new Vector3f(-.8f, -.8f, 0), new Vector3f(.8f, -.8f, 0),
                new Vector3f(.8f, .8f, 0), new Vector3f(0, 0, 0), new Vector3f(-.8f, .8f, 0));
        for (var ring : List.of(List.of(0, 1, 2, 3, 4), List.of(4, 3, 2, 1, 0))) {
            Model model = new Model(vertices, List.of(), List.of(), List.of(new Polygon(ring)));
            var picker = new MeshPicker(model);
            // Collinear vertices introduced by clipping can be omitted without changing the surface.
            assertTrue(picker.triangles().size() >= 2);
            var frame = picker.frame(identity(), 201, 201);
            assertNull(frame.pick(MeshPicker.Mode.FACES, 100, 40, false));
            assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 150, false));
            assertEquals(5, model.getPolygon(0).getVertexIndices().size());
        }
    }

    @Test
    void singularTransformAndDegenerateFacesDoNotThrowAndDepthIsClipped() {
        Matrix4f zero = new Matrix4f();
        var picker = new MeshPicker(triangle());
        assertNull(picker.frame(zero, 201, 201).pick(MeshPicker.Mode.FACES, 100, 100, false));
        Matrix4f outside = identity();
        outside.m23 = 2;
        assertNull(picker.frame(outside, 201, 201).pick(MeshPicker.Mode.VERTICES, 50, 150, true));
        Model degenerate = new Model(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(2, 0, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2))));
        assertTrue(MeshTriangles.build(degenerate).isEmpty());
    }

    @Test
    void boundingHierarchyFindsOccludersAcrossMultipleLeaves() {
        Model model = triangle();
        // Many separated faces force hierarchy subdivision; a central front face still occludes the back point.
        for (int i = 0; i < 30; i++) {
            int first = model.getVertexCount();
            float x = 2 + i;
            model.addVertex(new Vector3f(x, 0, 0));
            model.addVertex(new Vector3f(x + .5f, 0, 0));
            model.addVertex(new Vector3f(x, .5f, 0));
            model.addPolygon(new Polygon(List.of(first, first + 1, first + 2)));
        }
        int hidden = model.getVertexCount();
        model.addVertex(new Vector3f(0, 0, .5f));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertFalse(frame.visibleVertex(hidden));
        assertTrue(frame.visibleVertex(0));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, 100, 100, false));
        assertEquals(MeshPicker.Hit.vertex(hidden), frame.pick(MeshPicker.Mode.VERTICES, 100, 100, true));
    }

    @Test
    void nearestDepthBreaksCoincidentVertexTieAndBehindCameraCannotBePicked() {
        Model model = triangle();
        model.addVertex(new Vector3f(-.5f, -.5f, -.5f));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.vertex(3), frame.pick(MeshPicker.Mode.VERTICES, 50, 150, true));
        Matrix4f behind = GraphicConveyor.perspective(1, 1, .1f, 100);
        Matrix4f translation = identity();
        translation.m23 = -3;
        behind.mul(translation);
        assertNull(new MeshPicker(model).frame(behind, 201, 201).pick(MeshPicker.Mode.VERTICES, 50, 150, true));
    }

    @Test
    void exampleModelsBuildPickingGeometryWithoutChangingTheirPolygons() throws Exception {
        for (String name : List.of("Teapot.obj", "Torus.obj")) {
            var path = java.nio.file.Path.of(java.util.Objects.requireNonNull(
                    getClass().getResource("/examples/" + name)).toURI());
            Model model = com.cgvsu.objreader.ObjReader.readFile(path);
            long revision = model.getRevision();
            var picker = new MeshPicker(model);
            assertFalse(picker.triangles().isEmpty());
            assertFalse(picker.edges().isEmpty());
            assertEquals(revision, model.getRevision());
            assertTrue(model.isObjSourceCurrent());
            for (var triangle : picker.triangles()) {
                var ring = model.getPolygon(triangle.face()).getVertexIndices();
                assertTrue(ring.containsAll(List.of(triangle.a(), triangle.b(), triangle.c())));
            }
        }
    }
}
