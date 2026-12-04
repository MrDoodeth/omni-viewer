package com.cgvsu;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Non-blocking, themed OK dialogs: one open, a bounded queue, identical pending reports deduplicated.
 */
final class ErrorDialogs implements AutoCloseable {
    private final Supplier<Window> owner;
    private final Runnable beforeShow;

    private record Pending(ErrorReport report, Runnable onDismiss) {
    }

    private final Queue<Pending> pending = new ArrayDeque<>();
    private final Set<String> fingerprints = new HashSet<>();
    private boolean showing;
    private volatile boolean closed;
    private Alert current;

    ErrorDialogs(Supplier<Window> owner, Runnable beforeShow) {
        this.owner = owner;
        this.beforeShow = beforeShow;
    }

    void show(ErrorReport report) {
        show(report, () -> {
        });
    }

    void show(ErrorReport report, Runnable onDismiss) {
        // No network reporting or hidden log files: diagnostics also go to the local console.
        System.err.println(report.details());
        synchronized (pending) {
            if (closed || fingerprints.contains(report.details()) || pending.size() >= 8) return;
            fingerprints.add(report.details());
            pending.add(new Pending(report, onDismiss));
            if (showing) return;
            showing = true;
        }
        scheduleNext();
    }

    private void scheduleNext() {
        try {
            Platform.runLater(this::presentNext);
        } catch (IllegalStateException unavailableToolkit) {
            synchronized (pending) {
                pending.clear();
                fingerprints.clear();
                showing = false;
            } // Console fallback when JavaFX cannot show a window.
        }
    }

    private void presentNext() {
        Pending next;
        synchronized (pending) {
            next = pending.poll();
            if (closed || next == null) {
                showing = false;
                return;
            }
        }
        ErrorReport report = next.report();
        try {
            beforeShow.run();
            Alert alert = new Alert(Alert.AlertType.ERROR, report.message(), ButtonType.OK);
            Window window = owner.get();
            if (window != null && window.isShowing()) alert.initOwner(window);
            alert.initModality(Modality.NONE); // A background scene must not block other tabs or I/O completion.
            alert.setTitle(report.title());
            alert.setHeaderText(report.heading());
            TextArea details = new TextArea(report.details());
            details.setEditable(false);
            details.setWrapText(false);
            details.setPrefColumnCount(75);
            details.setPrefRowCount(12);
            details.setAccessibleText("Technical details. Select text and press Ctrl+C to copy.");
            alert.getDialogPane().setExpandableContent(details);
            alert.getDialogPane().setExpanded(false);
            alert.setResizable(true);
            UiTheme.apply(alert);
            alert.setOnHidden(event -> {
                current = null;
                dismissed(next);
            });
            current = alert;
            alert.show();
        } catch (RuntimeException dialogFailure) {
            // Do not feed a failed error window back into the uncaught-exception handler.
            System.err.println("Cannot display the error window:");
            dialogFailure.printStackTrace(System.err);
            if (current != null) {
                current.setOnHidden(null);
                try {
                    current.close();
                } catch (RuntimeException closeFailure) {
                    closeFailure.printStackTrace(System.err);
                }
            }
            current = null;
            dismissed(next);
        }
    }

    private void dismissed(Pending next) {
        synchronized (pending) {
            fingerprints.remove(next.report().details());
        }
        try {
            if (!closed) next.onDismiss().run();
        } catch (RuntimeException dismissFailure) {
            dismissFailure.printStackTrace(System.err);
        } finally {
            scheduleNext();
        }
    }

    @Override
    public void close() {
        closed = true;
        synchronized (pending) {
            pending.clear();
            fingerprints.clear();
        }
        if (current != null) current.close(); // Owned and disposed on the JavaFX thread.
    }
}
