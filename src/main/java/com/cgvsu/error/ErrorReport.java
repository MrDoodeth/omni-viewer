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
                            + shortText(obj.getReason()) + "\n\nCheck the OBJ file and try again.");
            case FileAlreadyExistsException ignored -> new Description("Choose a new file name",
                    "Export creates a new OBJ file. Existing files are never overwritten.\nChoose a different name or folder.");
            case NoSuchFileException ignored -> new Description("File or folder not found",
                    "The file may have been moved, or the selected folder no longer exists.\nChoose an existing path and try again.");
            case AccessDeniedException ignored -> accessDenied();
            case SecurityException ignored -> accessDenied();
            case CharacterCodingException ignored -> new Description("Unsupported text encoding",
                    "The OBJ file could not be decoded as UTF-8.\nSave it as UTF-8 and try again.");
            case ObjWriterException error -> new Description("OBJ export could not be completed",
                    shortText(error.getMessage()) + "\n\nReview the export restrictions or choose another destination.");
            case IOException error -> new Description("File operation failed",
                    shortText(error.getMessage()) + "\n\nCheck the path, available disk space and file permissions, then try again.");
            default -> new Description("Unexpected error during the file operation",
                    "The operation could not be completed. Review the scene before trying again.\n"
                            + "If this happens again, restart Omni Viewer and share the technical details.");
        };
        return create(title, description.heading(), context + "\n\n" + description.explanation(), failure);
    }

    private static Description accessDenied() {
        return new Description("Access denied",
                "Omni Viewer does not have permission to access this path.\nCheck permissions or choose another file or folder.");
    }

    private record Description(String heading, String explanation) {}

    public static ErrorReport unexpected(String context, Throwable failure) {
        rethrowFatal(failure);
        return create("Omni Viewer — Error", "An unexpected error occurred",
                context + "\n\nThe last action could not be completed. Review the scene before continuing.\n"
                        + "If the problem repeats, restart Omni Viewer and share the technical details.", failure);
    }

    public static ErrorReport rendering(String scene, Throwable failure) {
        rethrowFatal(failure);
        return create("Omni Viewer — Preview error", "Cannot draw this frame",
                "Scene: " + scene + "\n\nAn error occurred while drawing this scene.\n"
                        + "Reload the model to try again. Other scenes remain available.", failure);
    }

    public static ErrorReport startup(Throwable failure) {
        rethrowFatal(failure);
        return create("Omni Viewer — Startup error", "Cannot start Omni Viewer",
                "The application could not be initialized. Close this window and try restarting.\n"
                        + "If the problem repeats, check the installation and share the technical details.", failure);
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
        if (text == null || text.isBlank()) return "No additional explanation was provided.";
        return text.length() <= 500 ? text : text.substring(0, 500) + "…";
    }
}
