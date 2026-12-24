package com.cgvsu.scene;

import com.cgvsu.math.Vector3f;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ScenePresentationTest {
    private SceneDocument loaded() {
        var scene = new SceneDocument();
        scene.addModel(ObjReader.read("v 0 0 0\nv 2 0 0\nv 0 2 0\nvt 0 0\nf 1/1 2/1 3/1"), Path.of("model.obj"), 1);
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
        assertFalse(scene.getActiveModel().hasUnsavedChanges());
        assertThrows(UnsupportedOperationException.class, () -> scene.getCameras().clear());
    }

    @Test
    void cameraOwnershipLastCameraAndStableNamesAreEnforced() {
        var scene = loaded();
        assertThrows(IllegalStateException.class, scene::removeActiveCamera);
        assertThrows(IllegalArgumentException.class,
                () -> scene.selectCamera(new SceneDocument().getActiveCamera()));
        var first = scene.getActiveCamera();
        var removed = scene.addCamera();
        assertEquals("Camera 2", removed.name());
        scene.removeActiveCamera();
        assertSame(first, scene.getActiveCamera());
        assertThrows(IllegalArgumentException.class, () -> scene.selectCamera(removed));
        assertEquals("Camera 3", scene.addCamera().name());
    }

    @Test
    void settingsAndTexturesAreLocalDisplayStateNotObjChanges() {
        var scene = loaded().getActiveModel();
        var settings = new RenderSettings(true, true, true, 0x123456);
        scene.setRenderSettings(settings);
        scene.setTexture(new TextureData(Path.of("texture.png"), 1, 1, new int[]{0xff123456}));
        assertTrue(scene.hasTextureCoordinates());
        assertFalse(scene.hasUnsavedChanges());
        var other = new SceneModel("Other");
        assertEquals(RenderSettings.DEFAULT, other.getRenderSettings());
        assertNull(other.getTexture());
        scene.removeTexture();
        assertNull(scene.getTexture());
        assertEquals(new RenderSettings(true, false, true, 0x123456), scene.getRenderSettings());
        assertThrows(IllegalArgumentException.class, () -> new RenderSettings(true, false, false, 0xff123456));
    }

    @Test
    void addingGeometryPreservesOtherTextureAndSharedCameras() {
        var scene = loaded();
        var texture = new TextureData(Path.of("texture.png"), 1, 1, new int[]{0xff123456});
        scene.getActiveModel().setTexture(texture);
        scene.addCamera();
        var original = scene.getActiveModel();
        assertThrows(NullPointerException.class,
                () -> scene.addModel(null, Path.of("bad.obj"), 1));
        assertSame(texture, original.getTexture());
        var added = scene.addModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("new.obj"), 1);
        assertSame(texture, original.getTexture());
        assertNull(added.getTexture());
        assertFalse(added.hasTextureCoordinates());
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
