package com.thedynamiclinker.yhwh.tenistime;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class WorldClockTime {
    private static final DateTimeFormatter DECIMAL = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final String SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉";

    private WorldClockTime() {}

    static String decimal(ZonedDateTime time) {
        return DECIMAL.format(time);
    }

    static String notation(ZonedDateTime time) {
        return field(time.getHour()) + " : " + field(time.getMinute());
    }

    static String offset(ZonedDateTime time) {
        String offset = time.getOffset().getId();
        return "Z".equals(offset) ? "UTC" : "UTC" + offset.replace('-', '−');
    }

    private static String field(int value) {
        if (value == 0) return "00";
        if (value == 1) return "01";

        StringBuilder digits = new StringBuilder("10");
        if (value >= 10) digits.append(SUBSCRIPTS.charAt(value / 10));
        return digits.append(SUBSCRIPTS.charAt(value % 10)).toString();
    }
}
