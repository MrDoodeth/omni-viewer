package com.cgvsu.model;

import java.util.List;

/**
 * A complete polygon with zero-based indices. Bounds against geometry are checked by Model.
 */
public final class Polygon {
    private List<Integer> vertexIndices;
    private List<Integer> textureVertexIndices;
    private List<Integer> normalIndices;

    public Polygon(List<Integer> vertices) {
        this(vertices, List.of(), List.of());
    }

    public Polygon(List<Integer> vertices, List<Integer> textures, List<Integer> normals) {
        setIndices(vertices, textures, normals);
    }

    public List<Integer> getVertexIndices() {
        return vertexIndices;
    }

    public List<Integer> getTextureVertexIndices() {
        return textureVertexIndices;
    }

    public List<Integer> getNormalIndices() {
        return normalIndices;
    }

    public void setVertexIndices(List<Integer> indices) {
        setIndices(indices, textureVertexIndices, normalIndices);
    }

    public void setTextureVertexIndices(List<Integer> indices) {
        setIndices(vertexIndices, indices, normalIndices);
    }

    public void setNormalIndices(List<Integer> indices) {
        setIndices(vertexIndices, textureVertexIndices, indices);
    }

    /**
     * Validate and replace all attributes together, never exposing an incomplete polygon.
     */
    public void setIndices(List<Integer> vertices, List<Integer> textures, List<Integer> normals) {
        List<Integer> newVertices = copyIndices(vertices, "Vertex");
        List<Integer> newTextures = copyIndices(textures, "Texture");
        List<Integer> newNormals = copyIndices(normals, "Normal");
        if (newVertices.size() < 3) throw new IllegalArgumentException("A polygon must have at least three vertices.");
        checkAttributeCount(newTextures, newVertices.size(), "Texture");
        checkAttributeCount(newNormals, newVertices.size(), "Normal");
        vertexIndices = newVertices;
        textureVertexIndices = newTextures;
        normalIndices = newNormals;
    }

    public Polygon copy() {
        return new Polygon(vertexIndices, textureVertexIndices, normalIndices);
    }

    private static List<Integer> copyIndices(List<Integer> indices, String kind) {
        if (indices == null) throw new IllegalArgumentException(kind + " indices must not be null.");
        for (Integer index : indices) {
            if (index == null || index < 0)
                throw new IllegalArgumentException(kind + " indices must be nonnegative and non-null.");
        }
        return List.copyOf(indices);
    }

    private static void checkAttributeCount(List<Integer> indices, int count, String kind) {
        if (!indices.isEmpty() && indices.size() != count) {
            throw new IllegalArgumentException(kind + " indices must be empty or match the vertex count.");
        }
    }
}
