package com.cgvsu.ui;

import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.CameraNavigation;
import com.cgvsu.scene.SceneDocument;
import javafx.animation.AnimationTimer;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import java.util.EnumSet;

/**
 * Viewport-scoped input: WASD/QE move, RMB looks, MMB moves, wheel moves forward/back.
 */
final class CameraInput {
    private static final double LOOK_SENSITIVITY = .004;
    private static final double MOVE_SENSITIVITY = .002;
    private final StackPane viewport;
    private final SceneDocument scene;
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
    private MouseButton dragging;
    private double lastX, lastY;
    private long lastTick;

    CameraInput(StackPane viewport, SceneDocument scene) {
        this.viewport = viewport;
        this.scene = scene;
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
        double forward = (keys.contains(KeyCode.W) ? 1 : 0) - (keys.contains(KeyCode.S) ? 1 : 0);
        double right = (keys.contains(KeyCode.D) ? 1 : 0) - (keys.contains(KeyCode.A) ? 1 : 0);
        double up = (keys.contains(KeyCode.E) ? 1 : 0) - (keys.contains(KeyCode.Q) ? 1 : 0);
        double distance = movementSpeed() * seconds * (keys.contains(KeyCode.SHIFT) ? 3 : 1);
        try {
            CameraNavigation.move(scene.getCamera(), forward, right, up, distance);
        } catch (IllegalArgumentException exception) {
            reset();
        } // Precision limits: keep last valid pose.
    }

    private double movementSpeed() {
        var camera = scene.getCamera();
        Vector3f direction = camera.getForwardDirection();
        return Math.clamp(direction.length() * .6, .1, 10000);
    }

    private void mousePressed(MouseEvent event) {
        viewport.requestFocus();
        lastX = event.getSceneX();
        lastY = event.getSceneY();
        dragging = event.getButton();
        event.consume();
    }

    private void mouseDragged(MouseEvent event) {
        if (dragging == null) return;
        double dx = event.getSceneX() - lastX, dy = event.getSceneY() - lastY;
        lastX = event.getSceneX();
        lastY = event.getSceneY();
        try {
            switch (dragging) {
                case MouseButton.SECONDARY:
                    CameraNavigation.rotate(scene.getCamera(), dx * LOOK_SENSITIVITY, -dy * LOOK_SENSITIVITY);
                    break;
                case MouseButton.MIDDLE:
                    // От Андрея: сохраняем величину dx/dy; чувствительность теперь на пиксель,
                    // а не на событие мыши. Знаки и зависимость от дистанции камеры прежние.
                    double sensitivity = movementSpeed() * MOVE_SENSITIVITY;
                    CameraNavigation.pan(scene.getCamera(), -dx * sensitivity, dy * sensitivity);
                    break;
            }
        } catch (IllegalArgumentException exception) {
            reset();
        }
        event.consume();
    }

    private void mouseReleased(MouseEvent event) {
        // От Андрея: завершаем и MMB, и RMB при отпускании именно перетаскиваемой кнопки.
        // Отпускание другой кнопки не должно прерывать текущий жест.
        if (event.getButton() == dragging) dragging = null;
    }

    private void scroll(ScrollEvent event) {
        if (event.getDeltaY() == 0 || event.isControlDown() || event.isMetaDown() || event.isAltDown()) return;
        float forward = event.getDeltaY() > 0 ? 1 : -1;
        float distance = (float) (movementSpeed() * Math.min(Math.abs(event.getDeltaY()) / 400, 2));
        try {
            CameraNavigation.move(scene.getCamera(), forward, 0, 0, distance);
        } catch (IllegalArgumentException exception) {
            reset();
        }
        event.consume();
    }

    void reset() {
        keys.clear();
        dragging = null;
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
