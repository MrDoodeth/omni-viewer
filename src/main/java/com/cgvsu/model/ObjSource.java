package com.cgvsu.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Original OBJ text and its base directory, retained for lossless export of an unchanged model.
 * This does not represent the contents of external MTL files or textures.
 */
public record ObjSource(String text, Path baseDirectory, boolean hasMaterialLibrary,
                        List<String> preservedOnlyFeatures) {
    public ObjSource {
        Objects.requireNonNull(text, "text");
        preservedOnlyFeatures = List.copyOf(Objects.requireNonNull(preservedOnlyFeatures, "preservedOnlyFeatures"));
        if (baseDirectory != null) baseDirectory = baseDirectory.toAbsolutePath().normalize();
    }
}
