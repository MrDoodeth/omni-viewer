package com.cgvsu.editor;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.render_engine.GraphicConveyor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MeshPickerTest {
    private Model triangle() {
        return new Model(List.of(new Vector3f(-.5f, -.5f, 0), new Vector3f(.5f, -.5f, 0), new Vector3f(0, .5f, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2))));
    }

    private Matrix4f identity() {
        return Matrix4f.identity();
    }

    @Test
    void hitPayloadMustMatchSelectionMode() {
        assertThrows(IllegalArgumentException.class, () -> new MeshPicker.Hit(MeshPicker.Mode.VERTICES, -1, null));
        assertThrows(IllegalArgumentException.class,
                () -> new MeshPicker.Hit(MeshPicker.Mode.FACES, 0, new MeshTopology.Edge(0, 1)));
        assertThrows(IllegalArgumentException.class, () -> new MeshPicker.Hit(MeshPicker.Mode.EDGES, 0, null));
        assertThrows(NullPointerException.class, () -> new MeshPicker.Hit(null, 0, null));
    }

    @Test
    void picksVerticesWithEightPixelToleranceAndRejectsOutsideViewport() {
        var frame = new MeshPicker(triangle()).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.vertex(0), frame.pick(MeshPicker.Mode.VERTICES, 54, 153));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, 60, 160));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, -1, 50));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, Double.NaN, 50));
    }

    @Test
    void picksClosingEdgeAndFaceInteriorWithoutTriangleGeometry() {
        var frame = new MeshPicker(triangle()).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.edge(new MeshTopology.Edge(0, 1)), frame.pick(MeshPicker.Mode.EDGES, 100, 152));
        assertEquals(MeshPicker.Hit.edge(new MeshTopology.Edge(2, 0)), frame.pick(MeshPicker.Mode.EDGES, 75, 100));
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 100));
        assertEquals(3, frame.face(0).size());
        assertNull(frame.pick(MeshPicker.Mode.FACES, 10, 10));
    }

    @Test
    void hiddenVerticesAndEdgesCannotBeSelectedAndNearestFaceWins() {
        Model model = triangle();
        model.addVertex(new Vector3f(0, 0, .5f));
        model.addVertex(new Vector3f(.1f, 0, .5f));
        model.addVertex(new Vector3f(0, .1f, .5f));
        model.addPolygon(new Polygon(List.of(3, 4, 5)));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertFalse(frame.visibleVertex(3));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, 100, 100));
        assertNull(frame.pick(MeshPicker.Mode.EDGES, 105, 100));
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 102, 98));
    }

    @Test
    void concavePolygonContainmentAndOverlayPreserveWholeOutlineInEitherWinding() {
        var vertices = List.of(new Vector3f(-.8f, -.8f, 0), new Vector3f(.8f, -.8f, 0),
                new Vector3f(.8f, .8f, 0), new Vector3f(0, 0, 0), new Vector3f(-.8f, .8f, 0));
        for (var ring : List.of(List.of(0, 1, 2, 3, 4), List.of(4, 3, 2, 1, 0))) {
            Model model = new Model(vertices, List.of(), List.of(), List.of(new Polygon(ring)));
            var frame = new MeshPicker(model).frame(identity(), 201, 201);
            assertNull(frame.pick(MeshPicker.Mode.FACES, 100, 40));
            assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 150));
            assertEquals(5, frame.face(0).size());
            assertEquals(ring, model.getPolygon(0).getVertexIndices());
        }
    }

    @Test
    void collinearLeadingCornersStillDefineASelectablePolygon() {
        Model model = new Model(List.of(new Vector3f(-.5f, -.5f, 0), new Vector3f(0, -.5f, 0),
                new Vector3f(.5f, -.5f, 0), new Vector3f(.5f, .5f, 0), new Vector3f(-.5f, .5f, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2, 3, 4))));
        assertEquals(MeshPicker.Hit.face(0), new MeshPicker(model).frame(identity(), 201, 201)
                .pick(MeshPicker.Mode.FACES, 100, 100));
    }

    @Test
    void projectionUsesTransformsAndPerspective() {
        Matrix4f mvp = GraphicConveyor.perspective(1, 1, .1f, 100);
        Matrix4f translation = new Matrix4f(
                1, 0, 0, 0.4f,
                0, 1, 0, 0,
                0, 0, 1, 3,
                0, 0, 0, 1
        );
        mvp = mvp.multiply(translation);
        var frame = new MeshPicker(triangle()).frame(mvp, 801, 801);
        var p = frame.vertex(0);
        assertEquals(MeshPicker.Hit.vertex(0), frame.pick(MeshPicker.Mode.VERTICES, p.x(), p.y()));
        assertNotNull(frame.pick(MeshPicker.Mode.FACES, frame.vertex(2).x(), 400));
    }

    @Test
    void collapsedOrClippedFacesAreNotSelectableAndDoNotThrow() {
        var picker = new MeshPicker(triangle());
        assertNull(picker.frame(Matrix4f.zero(), 201, 201).pick(MeshPicker.Mode.FACES, 100, 100));
        Matrix4f outside = new Matrix4f(
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 2,
                0, 0, 0, 1
        );
        assertNull(picker.frame(outside, 201, 201).pick(MeshPicker.Mode.VERTICES, 50, 150));
        Model degenerate = new Model(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(2, 0, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2))));
        assertNull(new MeshPicker(degenerate).frame(identity(), 201, 201).pick(MeshPicker.Mode.FACES, 100, 100));
        Matrix4f behind = GraphicConveyor.perspective(1, 1, .1f, 100);
        Matrix4f shift = new Matrix4f(
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, -3,
                0, 0, 0, 1
        );
        behind = behind.multiply(shift);
        assertNull(picker.frame(behind, 201, 201).pick(MeshPicker.Mode.VERTICES, 50, 150));
    }

    @Test
    void overlappingProjectedVerticesPreferNearestDepth() {
        Model model = triangle();
        model.addVertex(new Vector3f(-.5f, -.5f, -.5f));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.vertex(3), frame.pick(MeshPicker.Mode.VERTICES, 50, 150));
    }

    @Test
    void depthIsComparedAtClickInsteadOfUsingAveragePolygonDepth() {
        Model model = new Model(List.of(new Vector3f(-.5f, -.5f, -.4f), new Vector3f(.5f, -.5f, .4f),
                new Vector3f(0, .5f, 0), new Vector3f(-.5f, -.5f, 0), new Vector3f(.5f, -.5f, 0),
                new Vector3f(0, .5f, 0)), List.of(), List.of(),
                List.of(new Polygon(List.of(0, 1, 2)), new Polygon(List.of(3, 4, 5))));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 75, 125));
        assertEquals(MeshPicker.Hit.face(1), frame.pick(MeshPicker.Mode.FACES, 125, 125));
    }

    @Test
    void visiblePartOfFaceAndEdgesCrossingNearPlaneRemainSelectable() {
        Model model = triangle();
        model.setVertex(2, new Vector3f(0, .5, -2));
        var frame = new MeshPicker(model).frame(identity(), 201, 201);
        assertEquals(4, frame.face(0).size());
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 125));
        assertEquals(MeshPicker.Hit.edge(new MeshTopology.Edge(0, 2)), frame.pick(MeshPicker.Mode.EDGES, 62.5, 125));
        assertNull(frame.pick(MeshPicker.Mode.FACES, 100, 60));
    }

    @Test
    void sceneDepthPreventsSelectingAndHighlightingGeometryBehindAnotherObject() {
        var frame = new MeshPicker(triangle()).frame(identity(), 201, 201, (x, y) -> -.5);
        assertNull(frame.pick(MeshPicker.Mode.FACES, 100, 100));
        assertNull(frame.pick(MeshPicker.Mode.EDGES, 100, 150));
        assertNull(frame.pick(MeshPicker.Mode.VERTICES, 50, 150));
        assertFalse(frame.visibleVertex(0));
    }

    @Test
    void clippingThroughCameraPlaneDoesNotDiscardWholePolygon() {
        Model model = new Model(List.of(new Vector3f(-.5, -.5, 1), new Vector3f(.5, -.5, 1),
                new Vector3f(0, .5, -.1)), List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2))));
        var projection = GraphicConveyor.perspective(1, 1, .01, 100);
        var frame = new MeshPicker(model).frame(projection, 201, 201);
        assertFalse(frame.face(0).isEmpty());
        assertEquals(MeshPicker.Hit.face(0), frame.pick(MeshPicker.Mode.FACES, 100, 100));
    }
}
