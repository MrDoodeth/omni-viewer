package com.cgvsu;

import com.cgvsu.objreader.ObjReaderException;
import com.cgvsu.objwriter.ObjWriterException;
import org.junit.jupiter.api.Test;

import java.io.UncheckedIOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.AccessDeniedException;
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
        assertEquals("File or folder not found", report(new NoSuchFileException("missing.obj")).heading());
        assertEquals("Access denied", report(new AccessDeniedException("locked.obj")).heading());
        assertEquals("Unsupported text encoding", report(new UncheckedIOException(new MalformedInputException(1))).heading());
        assertTrue(report(new ObjWriterException("Cannot reconcile edited source records.")).message().contains("Cannot reconcile"));
    }

    @Test
    void unexpectedErrorsDoNotClaimThatChangesWereRolledBack() {
        var report = ErrorReport.unexpected("Applying geometry", new IllegalStateException());
        assertTrue(report.message().contains("Review the scene"));
        assertFalse(report.message().contains("null"));
        assertTrue(report.details().contains("IllegalStateException"));
    }

    @Test
    void renderAndStartupErrorsExplainRecoveryWithoutPromisingFullRecovery() {
        assertTrue(ErrorReport.rendering("Scene 1", new RuntimeException()).message().contains("Retry preview"));
        assertTrue(ErrorReport.startup(new RuntimeException()).message().contains("restarting"));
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
