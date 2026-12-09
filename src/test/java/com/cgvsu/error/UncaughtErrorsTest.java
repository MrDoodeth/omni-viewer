package com.cgvsu.error;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class UncaughtErrorsTest {
    @Test
    void reportsUiAndUnhandledWorkerFailuresAndRestoresHandlers() throws Exception {
        var previousDefault = Thread.getDefaultUncaughtExceptionHandler();
        var previousUi = Thread.currentThread().getUncaughtExceptionHandler();
        var seen = new AtomicReference<Throwable>();
        var reportedThread = new AtomicReference<Thread>();
        var workerReported = new CountDownLatch(1);
        var uiFailure = new IllegalArgumentException("UI failure");
        var workerFailure = new IllegalStateException("worker failure");
        try (var handler = new UncaughtErrors((thread, failure) -> {
            reportedThread.set(thread);
            seen.set(failure);
            if (failure == workerFailure) workerReported.countDown();
        })) {
            Thread.currentThread().getUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), uiFailure);
            assertSame(uiFailure, seen.get());
            Thread worker = new Thread(() -> {
                throw workerFailure;
            }, "test-error-worker");
            worker.start();
            assertTrue(workerReported.await(5, TimeUnit.SECONDS));
            worker.join();
            assertSame(workerFailure, seen.get());
            assertSame(worker, reportedThread.get());
        }
        assertSame(previousDefault, Thread.getDefaultUncaughtExceptionHandler());
        assertSame(previousUi, Thread.currentThread().getUncaughtExceptionHandler());
    }

    @Test
    void fatalFailuresAreDelegatedAndDoNotInvokeTheDialogReporter() {
        var previousDefault = Thread.getDefaultUncaughtExceptionHandler();
        var fatalSeen = new AtomicReference<Throwable>();
        var fatal = new OutOfMemoryError("synthetic");
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> fatalSeen.set(failure));
        try (var handler = new UncaughtErrors((thread, failure) -> fail("Fatal failures must not open recoverable dialogs"))) {
            Thread.getDefaultUncaughtExceptionHandler().uncaughtException(new Thread(), fatal);
            assertSame(fatal, fatalSeen.get());
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousDefault);
        }
    }
}
