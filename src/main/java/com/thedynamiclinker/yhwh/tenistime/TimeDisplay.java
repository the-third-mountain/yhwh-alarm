package com.thedynamiclinker.yhwh.tenistime;

import java.util.Locale;

final class TimeDisplay {
    enum Unit { HOURS, MINUTES, SECONDS, CENTISECONDS }

    record Base(long value, Unit unit) {}

    private TimeDisplay() {}

    static long roundedSeconds(long milliseconds) {
        return (milliseconds + 999) / 1000;
    }

    static Base countdownBase(long milliseconds) {
        long seconds = roundedSeconds(milliseconds);
        if (seconds >= 7200 && seconds % 3600 == 0) return new Base(seconds / 3600, Unit.HOURS);
        if (seconds >= 120 && seconds % 60 == 0) return new Base(seconds / 60, Unit.MINUTES);
        if (seconds >= 2) return new Base(seconds, Unit.SECONDS);
        return new Base(seconds * 100, Unit.CENTISECONDS);
    }

    static Base stopwatchBase(long milliseconds) {
        return new Base(milliseconds / 10, Unit.CENTISECONDS);
    }

    static String clock(long milliseconds, boolean stopwatch, Locale locale) {
        long seconds = stopwatch ? milliseconds / 1000 : roundedSeconds(milliseconds);
        long minutes = seconds / 60;
        String whole = minutes >= 60
                ? String.format(locale, "%02d:%02d:%02d", minutes / 60, minutes % 60, seconds % 60)
                : String.format(locale, "%02d:%02d", minutes, seconds % 60);
        return stopwatch ? whole + String.format(locale, ".%02d", (milliseconds / 10) % 100) : whole;
    }
}
