package com.cgvsu.scene;

import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import com.cgvsu.math.Vector3f;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ScenePresentationTest {
    private SceneDocument loaded() {
        var scene = new SceneWorkspace().getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 2 0 0\nv 0 2 0\nvt 0 0\nf 1/1 2/1 3/1"), Path.of("model.obj"), 1);
        return scene;
    }

    @Test
    void camerasCopyPoseAndProjectionWithoutSharingState() {
        var scene = loaded();
        var first = scene.getActiveCamera();
        first.camera().setAspectRatio(2);
        var second = scene.addCamera();
        assertSame(second.camera(), scene.getCamera());
        assertNotSame(first.camera(), second.camera());
        assertEquals(first.camera().getPosition(), second.camera().getPosition());
        assertEquals(first.camera().getProjectionMatrix(), second.camera().getProjectionMatrix());
        second.camera().translate(new Vector3f(2, 0, 0));
        assertNotEquals(first.camera().getPosition(), second.camera().getPosition());
        scene.selectCamera(first);
        assertSame(first.camera(), scene.getCamera());
        assertFalse(scene.hasUnsavedChanges());
        assertThrows(UnsupportedOperationException.class, () -> scene.getCameras().clear());
    }

    @Test
    void cameraOwnershipLastCameraAndStableNamesAreEnforced() {
        var scene = loaded();
        assertThrows(IllegalStateException.class, scene::removeActiveCamera);
        assertThrows(IllegalArgumentException.class,
                () -> scene.selectCamera(new SceneWorkspace().getActiveDocument().getActiveCamera()));
        var first = scene.getActiveCamera();
        var removed = scene.addCamera();
        assertEquals("Camera 2", removed.name());
        scene.removeActiveCamera();
        assertSame(first, scene.getActiveCamera());
        assertThrows(IllegalArgumentException.class, () -> scene.selectCamera(removed));
        assertEquals("Camera 3", scene.addCamera().name());
    }

    @Test
    void framingUsesTransformedGeometryAndOnlyMovesActiveCamera() {
        var scene = loaded();
        var first = scene.getActiveCamera();
        var originalPosition = first.camera().getPosition();
        scene.addCamera();
        scene.getTransform().setTranslation(new Vector3f(10, 20, 30));
        scene.frameModel(2);
        assertEquals(new Vector3f(11, 21, 30), scene.getCamera().getTarget());
        assertEquals(originalPosition, first.camera().getPosition());
        assertEquals(2, scene.getCamera().getProjectionMatrix().at(1, 1) / scene.getCamera().getProjectionMatrix().at(0, 0), 1e-5);
        assertEquals(0, scene.getModel().getVertex(0).x);
        assertEquals(new Vector3f(10, 20, 30), scene.getTransform().getTranslation());
    }

    @Test
    void settingsAndTexturesAreLocalDisplayStateNotObjChanges() {
        var scene = loaded();
        var settings = new RenderSettings(true, true, true, 0x123456);
        scene.setRenderSettings(settings);
        scene.setTexture(new TextureData(Path.of("texture.png"), 1, 1, new int[]{0xff123456}));
        assertTrue(scene.hasTextureCoordinates());
        assertFalse(scene.hasUnsavedChanges());
        var other = new SceneWorkspace().getActiveDocument();
        assertEquals(RenderSettings.DEFAULT, other.getRenderSettings());
        assertNull(other.getTexture());
        scene.removeTexture();
        assertNull(scene.getTexture());
        assertEquals(new RenderSettings(true, false, true, 0x123456), scene.getRenderSettings());
        assertThrows(IllegalArgumentException.class, () -> new RenderSettings(true, false, false, 0xff123456));
    }

    @Test
    void replacementClearsTextureOnlyOnSuccessAndKeepsCameras() {
        var scene = loaded();
        var texture = new TextureData(Path.of("texture.png"), 1, 1, new int[]{0xff123456});
        scene.setTexture(texture);
        scene.addCamera();
        assertThrows(IllegalArgumentException.class,
                () -> scene.installModel(new com.cgvsu.model.Model(), Path.of("bad.obj"), 1));
        assertSame(texture, scene.getTexture());
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("new.obj"), 1);
        assertNull(scene.getTexture());
        assertFalse(scene.hasTextureCoordinates());
        assertEquals(2, scene.getCameras().size());
    }

    @Test
    void texturePixelsAreOwnedAndBoundsChecked() {
        int[] pixels = {0xff123456, 0xffabcdef};
        var texture = new TextureData(Path.of("texture.png"), 2, 1, pixels);
        pixels[0] = 0;
        assertEquals(0xff123456, texture.argb(0, 0));
        assertEquals(0xffabcdef, texture.argb(1, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> texture.argb(2, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> texture.argb(-1, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> texture.argb(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new TextureData(Path.of("a"), 2, 2, pixels));
    }
}
