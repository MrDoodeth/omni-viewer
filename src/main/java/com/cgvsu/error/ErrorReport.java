package com.cgvsu.error;

import com.cgvsu.objreader.ObjReaderException;
import com.cgvsu.objwriter.ObjWriterException;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Human-readable error information, kept independent of JavaFX.
 */
public record ErrorReport(String title, String heading, String message, String details) {
    public static ErrorReport file(String title, String scene, Path path, Throwable failure) {
        rethrowFatal(failure);
        Throwable cause = unwrap(failure);
        String context = "Scene: " + scene + "\nFile: " + path.toAbsolutePath().normalize();
        var description = switch (cause) {
            case ObjReaderException obj -> new Description("Invalid OBJ file",
                    (obj.getLineNumber() > 0 ? "Line " + obj.getLineNumber() + ": " : "")
                            + shortText(obj.getReason()));
            case FileAlreadyExistsException ignored -> new Description("File already exists", "Choose a new file name.");
            case NoSuchFileException ignored -> new Description("File not found", "Check the selected path.");
            case AccessDeniedException ignored -> accessDenied();
            case SecurityException ignored -> accessDenied();
            case CharacterCodingException ignored -> new Description("Unsupported encoding", "Save the OBJ file as UTF-8.");
            case ObjWriterException error -> new Description("Cannot export OBJ", shortText(error.getMessage()));
            case IOException error -> new Description("File operation failed",
                    shortText(error.getMessage()));
            default -> new Description("File operation failed", "See details for more information.");
        };
        return create(title, description.heading(), context + "\n\n" + description.explanation(), failure);
    }

    private static Description accessDenied() {
        return new Description("Access denied",
                "Check permissions or choose another path.");
    }

    private record Description(String heading, String explanation) {}

    public static ErrorReport unexpected(String context, Throwable failure) {
        rethrowFatal(failure);
        return create("Omni Viewer — Error", "Unexpected error",
                context + "\n\nSee details for more information.", failure);
    }

    public static ErrorReport rendering(String scene, Throwable failure) {
        rethrowFatal(failure);
        return create("Omni Viewer — Preview error", "Cannot draw scene",
                "Scene: " + scene + "\n\nReload the model or see details.", failure);
    }

    public static ErrorReport startup(Throwable failure) {
        rethrowFatal(failure);
        return create("Omni Viewer — Startup error", "Cannot start Omni Viewer",
                "Restart the application or see details.", failure);
    }

    private static ErrorReport create(String title, String heading, String message, Throwable failure) {
        StringWriter trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace));
        String details = title + "\n" + message + "\n\n" + trace;
        if (details.length() > 65536) details = details.substring(0, 65536) + "\n[Details truncated]";
        return new ErrorReport(title, heading, message, details);
    }

    static Throwable unwrap(Throwable failure) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        while (visited.add(failure) && failure.getCause() != null
                && (failure instanceof CompletionException || failure instanceof ExecutionException
                || failure instanceof InvocationTargetException || failure instanceof UncheckedIOException)) {
            failure = failure.getCause();
        }
        return failure;
    }

    /**
     * Never promise recovery from a broken VM, class linkage or forced thread termination.
     */
    @SuppressWarnings("removal") // Legacy ThreadDeath must not be swallowed, even on JDKs that deprecate it.
    public static void rethrowFatal(Throwable failure) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        while (failure != null && visited.add(failure)) {
            if (failure instanceof VirtualMachineError fatal) throw fatal;
            if (failure instanceof ThreadDeath fatal) throw fatal;
            if (failure instanceof LinkageError fatal) throw fatal;
            failure = failure.getCause();
        }
    }

    private static String shortText(String text) {
        if (text == null || text.isBlank()) return "No details available.";
        return text.length() <= 500 ? text : text.substring(0, 500) + "…";
    }
}
