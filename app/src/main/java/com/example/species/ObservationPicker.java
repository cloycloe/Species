package com.example.species;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;

import java.util.Calendar;
import java.util.Locale;

/**
 * Chains system date + time pickers to produce epoch millis in the default timezone.
 */
public final class ObservationPicker {
    private ObservationPicker() {}

    public interface OnPicked {
        void onTimeMillis(long millis);
    }

    public static void show(Context context, long initialMillis, OnPicked onPicked) {
        if (context == null || onPicked == null) return;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(initialMillis > 0 ? initialMillis : System.currentTimeMillis());
        new DatePickerDialog(
                context,
                (v, year, month, dayOfMonth) -> {
                    Calendar d = Calendar.getInstance();
                    d.set(year, month, dayOfMonth,
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            0);
                    d.set(Calendar.MILLISECOND, 0);
                    new TimePickerDialog(
                            context,
                            (v2, hourOfDay, minute) -> {
                                d.set(Calendar.HOUR_OF_DAY, hourOfDay);
                                d.set(Calendar.MINUTE, minute);
                                onPicked.onTimeMillis(d.getTimeInMillis());
                            },
                            d.get(Calendar.HOUR_OF_DAY),
                            d.get(Calendar.MINUTE),
                            false
                    ).show();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    public static String formatDateTime(Locale locale, long millis) {
        if (millis <= 0) return "";
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT,
                locale != null ? locale : Locale.getDefault());
        return df.format(new java.util.Date(millis));
    }

    /** Prefer explicit field observation time, then server created time. */
    public static long displayMillis(long observedAt, long createdAt, long updatedAt) {
        if (observedAt > 0) return observedAt;
        if (createdAt > 0) return createdAt;
        return updatedAt;
    }
}
