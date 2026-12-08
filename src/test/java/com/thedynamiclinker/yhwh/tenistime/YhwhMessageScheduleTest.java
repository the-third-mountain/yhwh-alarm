package com.thedynamiclinker.yhwh.tenistime;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class YhwhMessageScheduleTest {
    private static final ZoneId CHICAGO = ZoneId.of("America/Chicago");
    private static final Instant EVENING = Instant.parse("2026-12-08T02:00:00Z");

    @Test
    public void remindersUseTheLocalTensWhenAlarmsAreDisabled() {
        List<AlarmClock.Alarm> alarms = List.of(new AlarmClock.Alarm(5, 7, 0, false));
        Instant nextTen = Instant.parse("2026-12-08T04:00:00Z");
        YhwhMessageSchedule.Delivery reminder = next(alarms, EVENING, Long.MIN_VALUE);
        assertEquals(YhwhMessageSchedule.Kind.REMINDER, reminder.kind());
        assertEquals(nextTen, reminder.when());

        YhwhMessageSchedule.Delivery later = YhwhMessageSchedule.next(alarms, EVENING, CHICAGO,
                Long.MIN_VALUE, nextTen);
        assertEquals(Instant.parse("2026-12-08T16:00:00Z"), later.when());
    }

    @Test
    public void sleepTalkIsAtNightAndExpiresBeforeTheFirstAlarm() {
        List<AlarmClock.Alarm> alarms = List.of(new AlarmClock.Alarm(5, 6, 0, true),
                new AlarmClock.Alarm(6, 7, 30, true));
        YhwhMessageSchedule.Delivery mumbles = next(alarms, EVENING, Long.MIN_VALUE);
        assertNotNull(mumbles);
        assertEquals(YhwhMessageSchedule.Kind.SLEEP_TALK, mumbles.kind());
        LocalTime local = mumbles.when().atZone(CHICAGO).toLocalTime();
        assertTrue(local.compareTo(LocalTime.of(22, 0)) >= 0 || local.isBefore(LocalTime.of(6, 0)));
        Instant morningAlarm = AlarmTime.next(6, 0, mumbles.when(), CHICAGO);
        assertTrue(mumbles.expires().isBefore(morningAlarm));

        YhwhMessageSchedule.Delivery following = next(alarms, mumbles.when(), mumbles.night());
        assertNotNull(following);
        assertTrue(following.night() > mumbles.night());
    }

    @Test
    public void anEarlyNightAlarmDoesNotHideTheGapBeforeTheMorningAlarm() {
        List<AlarmClock.Alarm> alarms = List.of(new AlarmClock.Alarm(5, 22, 3, true),
                new AlarmClock.Alarm(6, 7, 0, true));
        YhwhMessageSchedule.Delivery mumbles = next(alarms, EVENING, Long.MIN_VALUE);
        assertNotNull(mumbles);
        Instant eveningAlarm = LocalDate.ofEpochDay(mumbles.night()).atTime(22, 3)
                .atZone(CHICAGO).toInstant();
        assertTrue(mumbles.when().isAfter(eveningAlarm));
        assertTrue(mumbles.expires().isBefore(AlarmTime.next(7, 0, mumbles.when(), CHICAGO)));
    }

    @Test
    public void aDistantAfternoonAlarmDoesNotScheduleAnOvernightMessage() {
        assertNull(next(List.of(new AlarmClock.Alarm(5, 16, 30, true)), EVENING, Long.MIN_VALUE));
    }

    private static YhwhMessageSchedule.Delivery next(List<AlarmClock.Alarm> alarms, Instant after,
                                                      long lastSleepNight) {
        return YhwhMessageSchedule.next(alarms, after, CHICAGO, lastSleepNight, Instant.EPOCH);
    }
}
