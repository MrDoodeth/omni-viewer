package com.cgvsu.render_engine;

import com.cgvsu.model.Model;
import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.SceneCamera;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.TextureData;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;

/**
 * Remembers the last successfully drawn frame; does not own scene data or JavaFX objects.
 */
public final class RenderStateTracker {
    private State rendered;

    public boolean needsRender(SceneDocument scene, double width, double height) {
        return !capture(scene, width, height).equals(rendered);
    }

    /**
     * Call only after drawing succeeds, so a failed frame is never cached as valid.
     */
    public void markRendered(SceneDocument scene, double width, double height) {
        rendered = capture(scene, width, height);
    }

    public void invalidate() {
        rendered = null;
    }

    private static State capture(SceneDocument scene, double width, double height) {
        Model model = scene.getModel();
        Vector3f position = scene.getCamera().getPosition();
        Vector3f target = scene.getCamera().getTarget();
        return new State(scene, model, model == null ? -1 : model.getRevision(), width, height,
                position.x, position.y, position.z, target.x, target.y, target.z,
                new Matrix4f(scene.getTransform().toMatrix()), scene.getActiveCamera(),
                scene.getCamera().getProjectionMatrix(), scene.getRenderSettings(), scene.getTexture());
    }

    private record State(SceneDocument scene, Model model, long revision, double width, double height,
                         float eyeX, float eyeY, float eyeZ, float targetX, float targetY, float targetZ,
                         Matrix4f transform, SceneCamera activeCamera, Matrix4f projection,
                         RenderSettings settings, TextureData texture) {
    }
}
