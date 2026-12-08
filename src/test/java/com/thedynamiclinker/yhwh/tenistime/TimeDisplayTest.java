package com.thedynamiclinker.yhwh.tenistime;

import java.util.Locale;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class TimeDisplayTest {
    @Test public void countdownUsesAValidBaseForOneSecond() {
        assertEquals(new TimeDisplay.Base(0, TimeDisplay.Unit.CENTISECONDS), TimeDisplay.countdownBase(0));
        assertEquals(new TimeDisplay.Base(100, TimeDisplay.Unit.CENTISECONDS), TimeDisplay.countdownBase(1));
        assertEquals(new TimeDisplay.Base(2, TimeDisplay.Unit.SECONDS), TimeDisplay.countdownBase(1001));
        assertEquals(new TimeDisplay.Base(2, TimeDisplay.Unit.MINUTES), TimeDisplay.countdownBase(120_000));
        assertEquals(new TimeDisplay.Base(2, TimeDisplay.Unit.HOURS), TimeDisplay.countdownBase(7_200_000));
    }

    @Test public void elapsedTimeRoundsDownAndRemainingTimeRoundsUp() {
        assertEquals("01:00.99", TimeDisplay.clock(60_999, true, Locale.US));
        assertEquals("01:01", TimeDisplay.clock(60_999, false, Locale.US));
        assertEquals("01:00:00", TimeDisplay.clock(3_599_999, false, Locale.US));
        assertEquals(new TimeDisplay.Base(6099, TimeDisplay.Unit.CENTISECONDS), TimeDisplay.stopwatchBase(60_999));
    }
}
