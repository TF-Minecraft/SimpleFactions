package net.tfminecraft.simplefactions.economy.settlement;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * A new day starts at noon CET (Europe/Paris, so CEST in summer) by the calendar, not after a
 * day of server uptime: a crash or a lagging server no longer moves it.
 */
public final class NewDaySchedule {
    public static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    public static final LocalTime TIME = LocalTime.NOON;

    private NewDaySchedule() {}

    /** The latest new-day start at or before this instant, in epoch milliseconds. */
    public static long latestAtOrBefore(long millis) {
        ZonedDateTime at = Instant.ofEpochMilli(millis).atZone(ZONE);
        ZonedDateTime start = at.toLocalDate().atTime(TIME).atZone(ZONE);
        return (start.isAfter(at) ? start.minusDays(1) : start).toInstant().toEpochMilli();
    }

    /** The first new-day start after this instant, in epoch milliseconds. */
    public static long nextAfter(long millis) {
        // plusDays keeps noon local time across a daylight saving change.
        return Instant.ofEpochMilli(latestAtOrBefore(millis)).atZone(ZONE).plusDays(1).toInstant().toEpochMilli();
    }
}
