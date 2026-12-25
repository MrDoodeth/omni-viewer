package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;

/**
 * First-person movement in the camera basis; rotations use radians and a world-up axis.
 */
public final class CameraNavigation {
    private static final double MAX_PITCH = Math.toRadians(89);

    private CameraNavigation() {
    }

    /**
     * Forward/right/up inputs are signed speeds. Simultaneous inputs are normalized.
     */
    public static void move(Camera camera, double forward, double right, double up, double distance) {
        if (!Double.isFinite(forward) || !Double.isFinite(right) || !Double.isFinite(up)
                || !Double.isFinite(distance) || distance < 0) throw new IllegalArgumentException("Invalid movement.");
        Vector3f forwardAxis = camera.getForwardDirection().normalize();
        Vector3f upAxis = new Vector3f(0, 1, 0);
        Vector3f rightAxis = upAxis.cross(forwardAxis).normalize();
        Vector3f forwardMovement = forwardAxis.multiply(forward);
        Vector3f rightMovement = rightAxis.multiply(right);
        Vector3f upMovement = upAxis.multiply(up);
        Vector3f movement = forwardMovement.add(rightMovement).add(upMovement);
        double length = movement.length();
        if (length == 0 || distance == 0) return;
        movement = movement.multiply(distance / length);
        camera.translate(movement);
    }

    /**
     * От Андрея: мышь передаёт смещение, а не нажатые направления, поэтому здесь нет
     * нормализации, как в move(). Иначе 1 и 100 пикселей дают одинаковый сдвиг,
     * а результат жеста зависит от числа событий. Клавиатурный move() не меняем:
     * ему нормализация нужна, чтобы диагональное движение не было быстрее.
     */
    public static void pan(Camera camera, double right, double up) {
        if (!Double.isFinite(right) || !Double.isFinite(up))
            throw new IllegalArgumentException("Invalid pan displacement.");
        if (right == 0 && up == 0) return;
        // От Андрея: сохраняем прежние оси — вправо относительно камеры, вверх по миру.
        Vector3f upAxis = new Vector3f(0, 1, 0);
        Vector3f rightAxis = upAxis.cross(camera.getForwardDirection().normalize()).normalize();
        camera.translate(rightAxis.multiply(right).add(upAxis.multiply(up)));
    }

    /**
     * Positive yaw turns towards camera-right; positive pitch looks up.
     */
    public static void rotate(Camera camera, double yawDelta, double pitchDelta) {
        if (!Double.isFinite(yawDelta) || !Double.isFinite(pitchDelta))
            throw new IllegalArgumentException("Invalid rotation.");
        Vector3f eye = camera.getPosition();
        Vector3f direction = camera.getForwardDirection();
        double distance = direction.length();
        double yaw = Math.atan2(direction.x, direction.z) + yawDelta;
        double pitch = Math.clamp(Math.asin(direction.y / distance) + pitchDelta, -MAX_PITCH, MAX_PITCH);
        double horizontal = Math.cos(pitch);
        Vector3f target = new Vector3f(
                eye.x + distance * horizontal * Math.sin(yaw),
                eye.y + distance * Math.sin(pitch),
                eye.z + distance * horizontal * Math.cos(yaw)
        );
        camera.setPose(eye, target);
    }
}
