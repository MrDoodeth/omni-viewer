package com.cgvsu.ui;

import com.cgvsu.render_engine.CameraNavigation;
import com.cgvsu.scene.SceneWorkspace;
import javafx.animation.AnimationTimer;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import javax.vecmath.Vector3f;
import java.util.EnumSet;

/**
 * Viewport-scoped input: click the viewport, WASD/QE move, hold RMB to look, wheel moves forward/back.
 */
final class CameraInput {
    private static final double LOOK_SENSITIVITY = .004;
    private final StackPane viewport;
    private final SceneWorkspace workspace;
    private final EnumSet<KeyCode> keys = EnumSet.noneOf(KeyCode.class);
    private final EventHandler<KeyEvent> keyPressed = this::keyPressed;
    private final EventHandler<KeyEvent> keyReleased = this::keyReleased;
    private final EventHandler<MouseEvent> mousePressed = this::mousePressed;
    private final EventHandler<MouseEvent> mouseDragged = this::mouseDragged;
    private final EventHandler<MouseEvent> mouseReleased = this::mouseReleased;
    private final EventHandler<ScrollEvent> scroll = this::scroll;
    private final ChangeListener<Boolean> focusChanged = (observable, oldValue, focused) -> {
        if (!focused) reset();
    };
    private final ChangeListener<Scene> sceneChanged = (observable, oldScene, scene) -> attachScene(oldScene, scene);
    private final ChangeListener<Window> windowChanged = (observable, oldWindow, window) -> attachWindow(oldWindow, window);
    private final AnimationTimer timer;
    private boolean dragging;
    private double lastX, lastY;
    private long lastTick;

    CameraInput(StackPane viewport, SceneWorkspace workspace) {
        this.viewport = viewport;
        this.workspace = workspace;
        viewport.setFocusTraversable(true);
        viewport.addEventHandler(KeyEvent.KEY_PRESSED, keyPressed);
        viewport.addEventHandler(KeyEvent.KEY_RELEASED, keyReleased);
        viewport.addEventHandler(MouseEvent.MOUSE_PRESSED, mousePressed);
        viewport.addEventHandler(MouseEvent.MOUSE_DRAGGED, mouseDragged);
        viewport.addEventHandler(MouseEvent.MOUSE_RELEASED, mouseReleased);
        viewport.addEventHandler(ScrollEvent.SCROLL, scroll);
        viewport.focusedProperty().addListener(focusChanged);
        viewport.sceneProperty().addListener(sceneChanged);
        attachScene(null, viewport.getScene());
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastTick != 0 && !keys.isEmpty()) update(Math.min((now - lastTick) / 1e9, .1));
                lastTick = now;
            }
        };
        timer.start();
    }

    private void attachScene(Scene oldScene, Scene scene) {
        reset();
        if (oldScene != null) {
            oldScene.windowProperty().removeListener(windowChanged);
            attachWindow(oldScene.getWindow(), null);
        }
        if (scene != null) {
            scene.windowProperty().addListener(windowChanged);
            attachWindow(null, scene.getWindow());
        }
    }

    private void attachWindow(Window oldWindow, Window window) {
        reset();
        if (oldWindow != null) oldWindow.focusedProperty().removeListener(focusChanged);
        if (window != null) window.focusedProperty().addListener(focusChanged);
    }

    private void keyPressed(KeyEvent event) {
        if (event.isControlDown() || event.isAltDown() || event.isMetaDown()) return;
        if (isMovementKey(event.getCode())) {
            keys.add(event.getCode());
            event.consume();
        }
    }

    private void keyReleased(KeyEvent event) {
        if (keys.remove(event.getCode())) event.consume();
    }

    private static boolean isMovementKey(KeyCode code) {
        return code == KeyCode.W || code == KeyCode.A || code == KeyCode.S || code == KeyCode.D
                || code == KeyCode.Q || code == KeyCode.E || code == KeyCode.SHIFT;
    }

    void update(double seconds) {
        if (!Double.isFinite(seconds) || seconds <= 0) return;
        float forward = (keys.contains(KeyCode.W) ? 1 : 0) - (keys.contains(KeyCode.S) ? 1 : 0);
        float right = (keys.contains(KeyCode.D) ? 1 : 0) - (keys.contains(KeyCode.A) ? 1 : 0);
        float up = (keys.contains(KeyCode.E) ? 1 : 0) - (keys.contains(KeyCode.Q) ? 1 : 0);
        float distance = (float) (movementSpeed() * seconds * (keys.contains(KeyCode.SHIFT) ? 3 : 1));
        try {
            CameraNavigation.move(workspace.getActiveDocument().getCamera(), forward, right, up, distance);
        } catch (IllegalArgumentException exception) {
            reset();
        } // Precision limits: keep last valid pose.
    }

    private double movementSpeed() {
        var camera = workspace.getActiveDocument().getCamera();
        Vector3f direction = camera.getTarget();
        direction.sub(camera.getPosition());
        return Math.max(.1, Math.min(10000, direction.length() * .6));
    }

    private void mousePressed(MouseEvent event) {
        viewport.requestFocus();
        if (event.getButton() == MouseButton.SECONDARY) {
            dragging = true;
            lastX = event.getSceneX();
            lastY = event.getSceneY();
            event.consume();
        }
    }

    private void mouseDragged(MouseEvent event) {
        if (!dragging || !event.isSecondaryButtonDown()) return;
        double dx = event.getSceneX() - lastX, dy = event.getSceneY() - lastY;
        lastX = event.getSceneX();
        lastY = event.getSceneY();
        try {
            CameraNavigation.rotate(workspace.getActiveDocument().getCamera(), dx * LOOK_SENSITIVITY, -dy * LOOK_SENSITIVITY);
        } catch (IllegalArgumentException exception) {
            reset();
        }
        event.consume();
    }

    private void mouseReleased(MouseEvent event) {
        if (event.getButton() == MouseButton.SECONDARY) dragging = false;
    }

    private void scroll(ScrollEvent event) {
        if (event.getDeltaY() == 0 || event.isControlDown() || event.isMetaDown() || event.isAltDown()) return;
        float forward = event.getDeltaY() > 0 ? 1 : -1;
        float distance = (float) (movementSpeed() * Math.min(Math.abs(event.getDeltaY()) / 400, 2));
        try {
            CameraNavigation.move(workspace.getActiveDocument().getCamera(), forward, 0, 0, distance);
        } catch (IllegalArgumentException exception) {
            reset();
        }
        event.consume();
    }

    void reset() {
        keys.clear();
        dragging = false;
        lastTick = 0;
    }

    void dispose() {
        timer.stop();
        reset();
        attachScene(viewport.getScene(), null);
        viewport.sceneProperty().removeListener(sceneChanged);
        viewport.focusedProperty().removeListener(focusChanged);
        viewport.removeEventHandler(KeyEvent.KEY_PRESSED, keyPressed);
        viewport.removeEventHandler(KeyEvent.KEY_RELEASED, keyReleased);
        viewport.removeEventHandler(MouseEvent.MOUSE_PRESSED, mousePressed);
        viewport.removeEventHandler(MouseEvent.MOUSE_DRAGGED, mouseDragged);
        viewport.removeEventHandler(MouseEvent.MOUSE_RELEASED, mouseReleased);
        viewport.removeEventHandler(ScrollEvent.SCROLL, scroll);
    }
}
