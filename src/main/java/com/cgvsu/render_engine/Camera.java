package com.cgvsu.render_engine;
import com.cgvsu.model.NormalCalc;
import com.cgvsu.model.TriangulatedModel;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.CubeObjWriter;

import javax.vecmath.Vector3f;
import javax.vecmath.Matrix4f;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Camera {

    public Camera(
            final Vector3f position,
            final Vector3f target,
            final float fov,
            final float aspectRatio,
            final float nearPlane,
            final float farPlane) {
        this.position = position;
        this.target = target;
        this.fov = fov;
        this.aspectRatio = aspectRatio;
        this.nearPlane = nearPlane;
        this.farPlane = farPlane;
    }

    public void setPosition(final Vector3f position) {
        this.position = position;
    }

    public void setTarget(final Vector3f target) {
        this.target = target;
    }

    public void setAspectRatio(final float aspectRatio) {
        this.aspectRatio = aspectRatio;
    }

    public Vector3f getPosition() {
        return position;
    }

    public Vector3f getTarget() {
        return target;
    }

    public void movePosition(final Vector3f translation) {
        this.position.add(translation);
    }

    public void moveTarget(final Vector3f translation) {
        this.target.add(translation);
    }

    Matrix4f getViewMatrix() {
        return GraphicConveyor.lookAt(position, target);
    }

    Matrix4f getProjectionMatrix() {
        return GraphicConveyor.perspective(fov, aspectRatio, nearPlane, farPlane);
    }

    private Vector3f position;
    private Vector3f target;
    private float fov;
    private float aspectRatio;
    private float nearPlane;
    private float farPlane;

    public Camera copy(){
        return new Camera(position, target, fov, aspectRatio, nearPlane, farPlane);
    }
    public Camera placeCameraAtPos(Vector3f pos){
        return new Camera(pos, target, fov, aspectRatio, nearPlane, farPlane);
    }

    public TriangulatedModel getCameraModel() throws IOException {
        CubeObjWriter.writeCube(Path.of("src/main/resources/assets/temp/cammesh.obj"), 1, position.x, position.y, position.z);
        String fileContent = Files.readString(Path.of("src/main/resources/assets/temp/cammesh.obj"));
        TriangulatedModel camModel = new TriangulatedModel(ObjReader.read(fileContent));
        camModel.normals = NormalCalc.calculateVertexNormals(camModel);
        return camModel;
    }
}
