package com.cgvsu.scene;

import com.cgvsu.render_engine.GraphicConveyor;
import org.junit.jupiter.api.Test;

import javax.vecmath.Vector3f;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModelTransformTest {
    @Test
    void constructsColumnVectorModelMatrixWithoutMutatingGeometry() {
        ModelTransform transform = new ModelTransform();
        transform.setScale(new Vector3f(2, 3, 4));
        transform.setRotation(new Vector3f(0, 0, (float) (Math.PI / 2)));
        transform.setTranslation(new Vector3f(10, 20, 30));
        Vector3f point = new Vector3f(1, 2, 3);
        Vector3f result = GraphicConveyor.multiplyMatrix4ByVector3(transform.toMatrix(), point);
        assertEquals(16, result.x, 1e-5);
        assertEquals(18, result.y, 1e-5);
        assertEquals(42, result.z, 1e-5);
        assertEquals(new Vector3f(1, 2, 3), point);
    }

    @Test
    void gettersAndSettersDoNotShareMutableVectors() {
        ModelTransform transform = new ModelTransform();
        Vector3f input = new Vector3f(2, 3, 4);
        transform.setScale(input);
        input.x = 99;
        transform.getScale().y = 99;
        assertEquals(new Vector3f(2, 3, 4), transform.getScale());
        var matrix = transform.toMatrix();
        matrix.m00 = 99;
        assertEquals(2, transform.toMatrix().m00);
        assertThrows(IllegalArgumentException.class, () -> transform.setTranslation(new Vector3f(Float.NaN, 0, 0)));
    }

    @Test
    void resetRestoresIdentity() {
        ModelTransform transform = new ModelTransform();
        transform.setScale(new Vector3f(2, 3, 4));
        transform.setRotation(new Vector3f(1, 2, 3));
        transform.setTranslation(new Vector3f(4, 5, 6));
        transform.reset();
        assertEquals(GraphicConveyor.rotateScaleTranslate(), transform.toMatrix());
    }
}
