package com.cgvsu.math;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Matrix3fTest {
    @Test
    void inverseMultipliesToIdentityInBothOrdersWithoutChangingSource() {
        var matrix = new Matrix3f(1, 2, 3, 0, 1, 4, 5, 6, 0);
        var original = new Matrix3f(matrix);
        assertEquals(1, matrix.det());
        var inverse = matrix.inverted();
        var identity = new Matrix3f(Matrix.identity(3));
        assertTrue(matrix.multiply(inverse).approxEquals(identity));
        assertTrue(inverse.multiply(matrix).approxEquals(identity));
        assertEquals(original, matrix);
    }

    @Test
    void multiplicationUsesColumnVectorsAndLeavesOperandsUnchanged() {
        var matrix = new Matrix3f(1, 2, 3, 4, 5, 6, 7, 8, 9);
        var vector = new Vector3f(1, 2, 3);
        assertEquals(new Vector3f(14, 32, 50), matrix.multiply(vector));
        assertEquals(new Vector3f(1, 2, 3), vector);
        assertEquals(1, matrix.at(0, 0));
    }

    @Test
    void rejectsSingularInverseAndWrongDimensions() {
        assertThrows(ArithmeticException.class, () -> Matrix3f.zero().inverted());
        assertThrows(MatrixMathException.class, () -> new Matrix3f(Matrix.identity(4)));
        assertThrows(MatrixMathException.class, () -> Matrix3f.zero().multiply(Matrix4f.identity()));
    }
}
