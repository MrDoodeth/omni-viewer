package com.cgvsu.scene;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.render_engine.Camera;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * One scene: independent model objects, shared cameras and lights. UI-thread owned.
 */
public final class SceneDocument {
    private final List<SceneModel> models = new ArrayList<>();
    private final List<SceneCamera> cameras = new ArrayList<>();
    private final List<SceneLight> lights = new ArrayList<>();
    private SceneModel activeModel;
    private SceneCamera activeCamera;
    private int nextModelNumber = 1;
    private int nextCameraNumber = 1;
    private int nextLightNumber = 1;

    public SceneDocument() {
        activeCamera = new SceneCamera("Camera " + nextCameraNumber++,
                new Camera(new Vector3f(0, 0, 100), Vector3f.zero(), 1, 1, .01, 100000));
        cameras.add(activeCamera);
        addLight().setFollowCamera(true);
    }

    public List<SceneModel> getModels() {
        return List.copyOf(models);
    }

    public SceneModel getActiveModel() {
        return activeModel;
    }

    public boolean contains(SceneModel model) {
        return models.contains(model);
    }

    public SceneModel addModel(Model geometry, Path path, double aspectRatio) {
        // Frame only the first successful import. Adding objects preserves world coordinates and view.
        Camera pose = models.isEmpty() ? framedCamera(geometry, aspectRatio) : null;
        SceneModel added = new SceneModel("Model " + nextModelNumber++);
        added.installModel(geometry, path);
        if (pose != null) getCamera().setPose(pose.getPosition(), pose.getTarget());
        models.add(added);
        activeModel = added;
        return added;
    }

    public void selectModel(SceneModel model) {
        if (!contains(model)) throw new IllegalArgumentException("Model does not belong to this scene.");
        activeModel = model;
    }

    public void removeModel(SceneModel model) {
        int index = models.indexOf(model);
        if (index < 0) throw new IllegalArgumentException("Model does not belong to this scene.");
        if (model.isEditing()) throw new IllegalStateException("Close the edit session before removing the model.");
        models.remove(index);
        if (activeModel == model)
            activeModel = models.isEmpty() ? null : models.get(Math.min(index, models.size() - 1));
    }

    public Camera getCamera() {
        return activeCamera.camera();
    }

    public List<SceneCamera> getCameras() {
        return List.copyOf(cameras);
    }

    public SceneCamera getActiveCamera() {
        return activeCamera;
    }

    public SceneCamera addCamera() {
        activeCamera = new SceneCamera("Camera " + nextCameraNumber++, getCamera().copy());
        cameras.add(activeCamera);
        return activeCamera;
    }

    public void selectCamera(SceneCamera camera) {
        if (!cameras.contains(camera)) throw new IllegalArgumentException("Camera does not belong to this scene.");
        activeCamera = camera;
    }

    public void removeActiveCamera() {
        if (cameras.size() == 1) throw new IllegalStateException("A scene must keep at least one camera.");
        int index = cameras.indexOf(activeCamera);
        cameras.remove(index);
        activeCamera = cameras.get(Math.min(index, cameras.size() - 1));
    }

    public List<SceneLight> getLights() {
        return List.copyOf(lights);
    }

    public SceneLight addLight() {
        SceneLight light = new SceneLight("Light " + nextLightNumber++, getCamera().getPosition());
        lights.add(light);
        return light;
    }

    public void removeLight(SceneLight light) {
        if (!lights.remove(light)) throw new IllegalArgumentException("Light does not belong to this scene.");
    }

    private static Camera framedCamera(Model model, double aspectRatio) {
        if (model.getVertexCount() == 0) throw new IllegalArgumentException("Cannot frame a model without vertices.");
        if (!Double.isFinite(aspectRatio) || aspectRatio <= 0)
            throw new IllegalArgumentException("Invalid viewport aspect ratio.");
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (var vertex : model.getVertices()) {
            minX = Math.min(minX, vertex.x);
            maxX = Math.max(maxX, vertex.x);
            minY = Math.min(minY, vertex.y);
            maxY = Math.max(maxY, vertex.y);
            minZ = Math.min(minZ, vertex.z);
            maxZ = Math.max(maxZ, vertex.z);
        }
        Vector3f target = new Vector3f(minX / 2 + maxX / 2, minY / 2 + maxY / 2, minZ / 2 + maxZ / 2);
        double size = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        double distance = Math.max(.1, size * 1.8 / Math.clamp(aspectRatio, .1, 1));
        return new Camera(new Vector3f(target.x, target.y, target.z + distance), target, 1, aspectRatio, .01, 100000);
    }
}
