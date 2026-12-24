package com.cgvsu.ui;

import java.util.Locale;

/** Consistent display formatting; the underlying value retains its full precision. */
final class DecimalDisplay {
    private DecimalDisplay() {
    }

    static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
