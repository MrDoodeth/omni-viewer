package com.cgvsu.error;

import java.util.function.BiConsumer;

/**
 * Last-resort boundary for JavaFX callbacks and otherwise-unhandled worker exceptions.
 */
public final class UncaughtErrors implements AutoCloseable {
    private final Thread uiThread;
    private final Thread.UncaughtExceptionHandler previousUi;
    private final Thread.UncaughtExceptionHandler previousDefault;
    private final Thread.UncaughtExceptionHandler handler;

    public UncaughtErrors(BiConsumer<Thread, Throwable> report) {
        uiThread = Thread.currentThread();
        previousUi = uiThread.getUncaughtExceptionHandler();
        previousDefault = Thread.getDefaultUncaughtExceptionHandler();
        handler = (thread, failure) -> {
            try {
                ErrorReport.rethrowFatal(failure);
            } catch (Error fatal) {
                // ThreadGroup delegates to the default handler: don't call back into ourselves.
                var previous = thread == uiThread && !(previousUi instanceof ThreadGroup) ? previousUi : previousDefault;
                if (previous != null) previous.uncaughtException(thread, fatal);
                else fatal.printStackTrace(System.err);
                return;
            }
            try {
                report.accept(thread, failure);
            } catch (RuntimeException reportingFailure) {
                failure.printStackTrace(System.err);
                reportingFailure.printStackTrace(System.err);
            }
        };
        Thread.setDefaultUncaughtExceptionHandler(handler);
        uiThread.setUncaughtExceptionHandler(handler);
    }

    @Override
    public void close() {
        if (Thread.getDefaultUncaughtExceptionHandler() == handler)
            Thread.setDefaultUncaughtExceptionHandler(previousDefault);
        if (uiThread.getUncaughtExceptionHandler() == handler)
            uiThread.setUncaughtExceptionHandler(previousUi instanceof ThreadGroup ? null : previousUi);
    }
}
