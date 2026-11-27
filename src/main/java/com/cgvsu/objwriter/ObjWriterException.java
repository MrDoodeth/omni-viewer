package com.cgvsu.objwriter;

public class ObjWriterException extends IllegalArgumentException {
    public ObjWriterException(String message) {
        super("Failed to write OBJ model. " + message);
    }
}
