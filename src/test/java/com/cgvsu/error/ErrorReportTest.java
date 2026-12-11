package com.cgvsu.error;

import com.cgvsu.objreader.ObjReaderException;
import com.cgvsu.objwriter.ObjWriterException;
import org.junit.jupiter.api.Test;

import java.io.UncheckedIOException;
import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

class ErrorReportTest {
    @Test
    void objErrorRetainsStructuredLineReasonAndOriginalStackTrace() {
        var exception = new ObjReaderException("Vertex index out of range.", 17);
        var report = ErrorReport.file("Cannot load model", "Scene 2", Path.of("bad.obj"), new CompletionException(exception));
        assertEquals(17, exception.getLineNumber());
        assertEquals("Vertex index out of range.", exception.getReason());
        assertEquals("Invalid OBJ file", report.heading());
        assertTrue(report.message().contains("Line 17"));
        assertTrue(report.message().contains("Scene 2"));
        assertTrue(report.message().contains("bad.obj"));
        assertTrue(report.details().contains("CompletionException"));
        assertTrue(report.details().contains("ObjReaderException"));
    }

    @Test
    void fileFailuresHaveActionableExplanations() {
        assertEquals("File not found", report(new NoSuchFileException("missing.obj")).heading());
        assertEquals("Access denied", report(new AccessDeniedException("locked.obj")).heading());
        assertEquals("Unsupported encoding", report(new UncheckedIOException(new MalformedInputException(1))).heading());
        assertTrue(report(new ObjWriterException("Cannot reconcile edited source records.")).message().contains("Cannot reconcile"));
    }

    @Test
    void unexpectedErrorsDoNotClaimThatChangesWereRolledBack() {
        var report = ErrorReport.unexpected("Applying geometry", new IllegalStateException());
        assertTrue(report.message().contains("See details"));
        assertFalse(report.message().contains("null"));
        assertTrue(report.details().contains("IllegalStateException"));
    }

    @Test
    void renderAndStartupErrorsExplainRecoveryWithoutPromisingFullRecovery() {
        assertTrue(ErrorReport.rendering("Scene 1", new RuntimeException()).message().contains("Reload"));
        assertTrue(ErrorReport.startup(new RuntimeException()).message().contains("Restart"));
    }

    @Test
    void conciseFileMessagesKeepReasonsAndUsefulContext() {
        assertTrue(report(new FileAlreadyExistsException("model.obj")).message().endsWith("Choose a new file name."));
        assertTrue(report(new NoSuchFileException("model.obj")).message().endsWith("Check the selected path."));
        assertTrue(report(new AccessDeniedException("model.obj")).message().endsWith("Check permissions or choose another path."));
        assertTrue(report(new SecurityException()).message().endsWith("Check permissions or choose another path."));
        assertTrue(report(new MalformedInputException(1)).message().endsWith("Save the OBJ file as UTF-8."));
        assertEquals("Cannot export OBJ", report(new ObjWriterException("Invalid geometry.")).heading());
        assertTrue(report(new IOException()).message().endsWith("No details available."));
        assertTrue(report(new IllegalStateException()).message().endsWith("See details for more information."));
    }

    @Test
    void excessiveObjMessageIsLimitedInTheMainDialog() {
        var report = report(new ObjReaderException("x".repeat(5000), 2));
        assertTrue(report.message().length() < 1000);
        assertTrue(report.details().contains("x".repeat(1000)));
    }

    @Test
    void wrappedFatalErrorsAreNotPresentedAsRecoverableExceptions() {
        var fatal = new OutOfMemoryError("synthetic test; no actual memory exhaustion");
        assertSame(fatal, assertThrows(OutOfMemoryError.class,
                () -> ErrorReport.unexpected("test", new CompletionException(fatal))));
        assertThrows(LinkageError.class, () -> ErrorReport.rethrowFatal(new LinkageError("synthetic")));
    }

    private ErrorReport report(Throwable failure) {
        return ErrorReport.file("Cannot load model", "Scene 1", Path.of("test.obj"), failure);
    }
}
