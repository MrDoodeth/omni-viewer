package com.cgvsu.objreader;

public class ObjReaderException extends RuntimeException {
    private final int lineNumber;
    private final String reason;

    public ObjReaderException(String errorMessage, int lineInd) {
        super("Error parsing OBJ file on line: " + lineInd + ". " + errorMessage);
        lineNumber = lineInd;
        reason = errorMessage;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public String getReason() {
        return reason;
    }
}
