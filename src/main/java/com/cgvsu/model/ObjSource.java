package com.cgvsu.model;

import java.nio.file.Path;
import java.util.Objects;

/** Original OBJ text and its base directory, retained for lossless export of an unchanged model.
 * This does not represent the contents of external MTL files or textures.
 */
public record ObjSource(String text, Path baseDirectory, boolean hasMaterialLibrary) {
    public ObjSource {
        Objects.requireNonNull(text, "text");
        if (baseDirectory != null) baseDirectory = baseDirectory.toAbsolutePath().normalize();
    }
}
