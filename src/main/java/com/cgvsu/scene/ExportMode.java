package com.cgvsu.scene;

/**
 * Both modes export current committed geometry, never an old copy of the imported OBJ.
 */
public enum ExportMode {
    APPLY_TRANSFORMS,
    LOCAL_COORDINATES
}
