package com.cgvsu.ui;

import javafx.scene.control.Dialog;
import javafx.scene.paint.Color;

import java.util.Objects;

/**
 * Canvas colors mirror the icon palette in theme.css; native window chrome stays OS-managed.
 */
public final class UiTheme {
    static final Color WIREFRAME = Color.web("#7697e8");
    static final Color VERTEX = Color.web("#25d9f5");
    static final Color SELECTION = Color.web("#d4a0ff");
    static final Color FACE_SELECTION = Color.web("#c294ff", .3);

    private UiTheme() {
    }

    static String stylesheet() {
        return Objects.requireNonNull(UiTheme.class.getResource("/com/cgvsu/theme.css")).toExternalForm();
    }

    public static void apply(Dialog<?> dialog) {
        var stylesheets = dialog.getDialogPane().getStylesheets();
        if (!stylesheets.contains(stylesheet())) stylesheets.add(stylesheet());
    }
}
