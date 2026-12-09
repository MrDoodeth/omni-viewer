package com.cgvsu.model;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Valid geometry owned by one document. No mutable internal data escapes through this API.
 * Mutations must be coordinated by the document owner; this class is not a concurrent editor.
 */
public final class Model {
    private List<Vector3f> vertices = new ArrayList<>();
    private List<Vector2f> textureVertices = new ArrayList<>();
    private List<Vector3f> normals = new ArrayList<>();
    private List<Polygon> polygons = new ArrayList<>();
    private long revision;
    private boolean readOnly;
    private ReadLease activeLease;
    private ObjSource objSource;
    private long objSourceRevision;

    private record Geometry(List<Vector3f> vertices, List<Vector2f> textures, List<Vector3f> normals,
                            List<Polygon> polygons) {
    }

    public Model() {
    }

    public Model(List<Vector3f> vertices, List<Vector2f> textures, List<Vector3f> normals, List<Polygon> polygons) {
        setGeometry(vertices, textures, normals, polygons);
    }

    public int getVertexCount() {
        return vertices.size();
    }

    public int getTextureVertexCount() {
        return textureVertices.size();
    }

    public int getNormalCount() {
        return normals.size();
    }

    public int getPolygonCount() {
        return polygons.size();
    }

    public long getRevision() {
        return revision;
    }

    /**
     * Reader-only provenance: source text remains valid only until the geometry changes.
     */
    public synchronized void attachObjSource(ObjSource source) {
        requireWritable();
        if (objSource != null) throw new IllegalStateException("OBJ source is already attached.");
        objSource = java.util.Objects.requireNonNull(source, "source");
        objSourceRevision = revision;
    }

    public synchronized ObjSource getObjSource() {
        return objSource;
    }

    public synchronized boolean isObjSourceCurrent() {
        return objSource != null && revision == objSourceRevision;
    }

    /**
     * Unmodifiable detached snapshots, including copies of the mutable vectors and polygons.
     */
    public List<Vector3f> getVertices() {
        return List.copyOf(copyVector3List(vertices));
    }

    public List<Vector2f> getTextureVertices() {
        return List.copyOf(copyVector2List(textureVertices));
    }

    public List<Vector3f> getNormals() {
        return List.copyOf(copyVector3List(normals));
    }

    public List<Polygon> getPolygons() {
        return polygons.stream().map(Polygon::copy).toList();
    }

    public Vector3f getVertex(int index) {
        return copyVector3(vertices.get(index));
    }

    public Vector2f getTextureVertex(int index) {
        return copyVector2(textureVertices.get(index));
    }

    public Vector3f getNormal(int index) {
        return copyVector3(normals.get(index));
    }

    public Polygon getPolygon(int index) {
        return polygons.get(index).copy();
    }

    /**
     * Transactional geometry replacement, also suitable for reindexing/deletion and bulk edits.
     * Failure leaves all old data and the revision unchanged. Empty geometry is valid.
     */
    public synchronized void setGeometry(List<Vector3f> vertices, List<Vector2f> textures,
                                         List<Vector3f> normals, List<Polygon> polygons) {
        requireWritable();
        replaceGeometry(prepareGeometry(vertices, textures, normals, polygons));
        revision++;
    }

    public synchronized void setVertices(List<Vector3f> values) {
        requireWritable();
        List<Vector3f> replacement = copyVector3List(values);
        validatePolygons(polygons, replacement.size(), textureVertices.size(), normals.size());
        vertices = replacement;
        revision++;
    }

    public synchronized void setTextureVertices(List<Vector2f> values) {
        requireWritable();
        List<Vector2f> replacement = copyVector2List(values);
        validatePolygons(polygons, vertices.size(), replacement.size(), normals.size());
        textureVertices = replacement;
        revision++;
    }

    public synchronized void setNormals(List<Vector3f> values) {
        requireWritable();
        List<Vector3f> replacement = copyVector3List(values);
        validatePolygons(polygons, vertices.size(), textureVertices.size(), replacement.size());
        normals = replacement;
        revision++;
    }

    public synchronized void setPolygons(List<Polygon> values) {
        requireWritable();
        List<Polygon> replacement = copyPolygons(values, vertices.size(), textureVertices.size(), normals.size());
        polygons = replacement;
        revision++;
    }

    public synchronized void setVertex(int index, Vector3f value) {
        requireWritable();
        vertices.set(index, copyVector3(value));
        revision++;
    }

    public synchronized void setTextureVertex(int index, Vector2f value) {
        requireWritable();
        textureVertices.set(index, copyVector2(value));
        revision++;
    }

    public synchronized void setNormal(int index, Vector3f value) {
        requireWritable();
        normals.set(index, copyVector3(value));
        revision++;
    }

    public synchronized void setPolygon(int index, Polygon value) {
        requireWritable();
        Polygon replacement = copyPolygon(value, vertices.size(), textureVertices.size(), normals.size());
        polygons.set(index, replacement);
        revision++;
    }

    public synchronized void addVertex(Vector3f value) {
        requireWritable();
        vertices.add(copyVector3(value));
        revision++;
    }

    public synchronized void addTextureVertex(Vector2f value) {
        requireWritable();
        textureVertices.add(copyVector2(value));
        revision++;
    }

    public synchronized void addNormal(Vector3f value) {
        requireWritable();
        normals.add(copyVector3(value));
        revision++;
    }

    public synchronized void addPolygon(Polygon value) {
        requireWritable();
        polygons.add(copyPolygon(value, vertices.size(), textureVertices.size(), normals.size()));
        revision++;
    }

    /**
     * Exclusive read lease; only its owner can release it. Mutations are rejected until close.
     */
    public synchronized ReadLease acquireReadLease() {
        if (readOnly) throw new IllegalStateException("Model is already in use.");
        readOnly = true;
        activeLease = new ReadLease();
        return activeLease;
    }

    public final class ReadLease implements AutoCloseable {
        private boolean closed;

        private ReadLease() {
        }

        @Override
        public void close() {
            synchronized (Model.this) {
                if (closed) return;
                closed = true;
                readOnly = false;
                activeLease = null;
            }
        }
    }

    private void requireWritable() {
        if (readOnly) throw new IllegalStateException("Model is locked by a file operation or edit session.");
    }

    /**
     * Transactional edit commit, allowed only to the holder of the current exclusive lease.
     */
    public synchronized void replaceUnderLease(ReadLease lease, List<Vector3f> vertices, List<Vector2f> textures,
                                               List<Vector3f> normals, List<Polygon> polygons) {
        if (lease == null || lease != activeLease || lease.closed)
            throw new IllegalStateException("Invalid model lease.");
        replaceGeometry(prepareGeometry(vertices, textures, normals, polygons));
        revision++;
    }

    private static Geometry prepareGeometry(List<Vector3f> vertices, List<Vector2f> textures,
                                            List<Vector3f> normals, List<Polygon> polygons) {
        List<Vector3f> newVertices = copyVector3List(vertices);
        List<Vector2f> newTextures = copyVector2List(textures);
        List<Vector3f> newNormals = copyVector3List(normals);
        List<Polygon> newPolygons = copyPolygons(polygons, newVertices.size(), newTextures.size(), newNormals.size());
        return new Geometry(newVertices, newTextures, newNormals, newPolygons);
    }

    private void replaceGeometry(Geometry geometry) {
        vertices = geometry.vertices();
        textureVertices = geometry.textures();
        normals = geometry.normals();
        polygons = geometry.polygons();
    }

    private static Vector3f copyVector3(Vector3f value) {
        if (value == null || !Float.isFinite(value.x) || !Float.isFinite(value.y) || !Float.isFinite(value.z)) {
            throw new IllegalArgumentException("3D coordinates must be finite and non-null.");
        }
        return new Vector3f(value.x, value.y, value.z);
    }

    private static Vector2f copyVector2(Vector2f value) {
        if (value == null || !Float.isFinite(value.x) || !Float.isFinite(value.y)) {
            throw new IllegalArgumentException("UV coordinates must be finite and non-null.");
        }
        return new Vector2f(value.x, value.y);
    }

    private static List<Vector3f> copyVector3List(List<Vector3f> values) {
        if (values == null) throw new IllegalArgumentException("Coordinate list must not be null.");
        List<Vector3f> copy = new ArrayList<>(values.size());
        for (Vector3f value : values) copy.add(copyVector3(value));
        return copy;
    }

    private static List<Vector2f> copyVector2List(List<Vector2f> values) {
        if (values == null) throw new IllegalArgumentException("UV list must not be null.");
        List<Vector2f> copy = new ArrayList<>(values.size());
        for (Vector2f value : values) copy.add(copyVector2(value));
        return copy;
    }

    private static List<Polygon> copyPolygons(List<Polygon> values, int vertices, int textures, int normals) {
        if (values == null) throw new IllegalArgumentException("Polygon list must not be null.");
        List<Polygon> copy = new ArrayList<>(values.size());
        for (Polygon value : values) copy.add(copyPolygon(value, vertices, textures, normals));
        return copy;
    }

    private static Polygon copyPolygon(Polygon value, int vertices, int textures, int normals) {
        if (value == null) throw new IllegalArgumentException("Polygon must not be null.");
        Polygon copy = value.copy();
        validatePolygon(copy, vertices, textures, normals);
        return copy;
    }

    private static void validatePolygons(List<Polygon> values, int vertices, int textures, int normals) {
        for (Polygon value : values) validatePolygon(value, vertices, textures, normals);
    }

    private static void validatePolygon(Polygon polygon, int vertices, int textures, int normals) {
        validateIndices(polygon.getVertexIndices(), vertices, "Vertex");
        validateIndices(polygon.getTextureVertexIndices(), textures, "Texture");
        validateIndices(polygon.getNormalIndices(), normals, "Normal");
    }

    private static void validateIndices(List<Integer> indices, int count, String kind) {
        for (int index : indices) {
            if (index >= count) throw new IllegalArgumentException(kind + " index out of range: " + index + ".");
        }
    }
}
