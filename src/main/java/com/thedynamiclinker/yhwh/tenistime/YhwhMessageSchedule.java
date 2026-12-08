package com.thedynamiclinker.yhwh.tenistime;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

final class YhwhMessageSchedule {
    enum Kind { SLEEP_TALK, REMINDER }

    record Delivery(Kind kind, Instant when, Instant expires, long night) {}

    private YhwhMessageSchedule() {}

    static Delivery next(List<AlarmClock.Alarm> alarms, Instant after, ZoneId zone,
                         long lastSleepNight, Instant lastReminder) {
        List<AlarmClock.Alarm> enabled = alarms.stream().filter(alarm -> alarm.enabled)
                .collect(Collectors.toList());
        if (enabled.isEmpty()) {
            Instant cutoff = later(after, lastReminder);
            Instant when = earlier(AlarmTime.next(10, 0, cutoff, zone),
                    AlarmTime.next(22, 0, cutoff, zone));
            return new Delivery(Kind.REMINDER, when, when.plus(Duration.ofHours(2)), 0);
        }

        LocalDate today = after.atZone(zone).toLocalDate();
        // A night belongs to its evening so that replies past midnight share its one limit.
        for (int offset = -1; offset <= 8; offset++) {
            LocalDate evening = today.plusDays(offset);
            long night = evening.toEpochDay();
            if (night <= lastSleepNight || Math.floorMod(night * 37, 11L) >= 4) continue;

            Instant nightStart = evening.atTime(22, 0).atZone(zone).toInstant();
            Instant nightEnd = evening.plusDays(1).atTime(6, 0).atZone(zone).toInstant();
            List<Instant> alarmsThatNight = enabled.stream()
                    .map(alarm -> AlarmTime.next(alarm.hour, alarm.minute, nightStart.minusMillis(1), zone))
                    .distinct().sorted().collect(Collectors.toList());
            Instant settled = nightStart.plus(Duration.ofMinutes(10));
            for (Instant wake : alarmsThatNight) {
                Instant first = later(settled, wake.minus(Duration.ofHours(8)));
                Instant last = earlier(nightEnd, wake.minus(Duration.ofMinutes(30)));
                settled = wake.plus(Duration.ofMinutes(30));
                long seconds = Duration.between(first, last).getSeconds();
                if (seconds < Duration.ofMinutes(30).getSeconds()) continue;

                long percent = 20 + Math.floorMod(night * 19, 41L);
                Instant when = first.plusSeconds(seconds * percent / 100);
                if (when.isAfter(after)) {
                    return new Delivery(Kind.SLEEP_TALK, when,
                            earlier(last, when.plus(Duration.ofHours(2))), night);
                }
            }
        }
        return null;
    }

    private static Instant earlier(Instant first, Instant second) {
        return first.isBefore(second) ? first : second;
    }

    private static Instant later(Instant first, Instant second) {
        return first.isAfter(second) ? first : second;
    }
}
