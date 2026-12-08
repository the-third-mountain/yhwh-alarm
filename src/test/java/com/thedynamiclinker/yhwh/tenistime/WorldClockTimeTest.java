package com.thedynamiclinker.yhwh.tenistime;

import static org.junit.Assert.assertEquals;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.Test;

public final class WorldClockTimeTest {
    @Test public void zeroAndOneRemainLiteral() {
        ZonedDateTime midnight = ZonedDateTime.parse("2026-12-08T00:01:00Z");
        assertEquals("00 : 01", WorldClockTime.notation(midnight));
        assertEquals("00:01", WorldClockTime.decimal(midnight));
        assertEquals("01 : 00", WorldClockTime.notation(midnight.plusMinutes(59)));
    }

    @Test public void independentBasesAndFractionalOffsetsFollowLocalTime() {
        Instant instant = Instant.parse("2026-12-07T23:32:00Z");
        ZonedDateTime kathmandu = instant.atZone(ZoneId.of("Asia/Kathmandu"));
        assertEquals("05:17", WorldClockTime.decimal(kathmandu));
        assertEquals("10₅ : 10₁₇", WorldClockTime.notation(kathmandu));
        assertEquals("UTC+05:45", WorldClockTime.offset(kathmandu));
        assertEquals(8, kathmandu.getDayOfMonth());
    }
}
